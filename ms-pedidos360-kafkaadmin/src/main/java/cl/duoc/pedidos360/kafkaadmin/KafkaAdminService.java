package cl.duoc.pedidos360.kafkaadmin;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AlterConfigOp;
import org.apache.kafka.clients.admin.ConfigEntry;
import org.apache.kafka.clients.admin.ConsumerGroupListing;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.admin.TopicDescription;
import org.apache.kafka.common.KafkaFuture;
import org.apache.kafka.common.config.ConfigResource;
import org.apache.kafka.common.errors.TopicExistsException;
import org.apache.kafka.common.errors.UnknownTopicOrPartitionException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import cl.duoc.pedidos360.common.ApiException;

/**
 * Toda la administración de tópicos y grupos vive aquí, encapsulando el AdminClient; el
 * controlador solo llama a métodos de alto nivel (mismo patrón que RabbitAdminService en mqadmin).
 */
@Service
class KafkaAdminService {
    private static final int TIMEOUT_S = 10;
    private final AdminClient admin;

    KafkaAdminService(AdminClient admin) {
        this.admin = admin;
    }

    void createTopic(String name, int partitions, int replicationFactor, Map<String, String> configs) {
        var topic = new NewTopic(name, partitions, (short) replicationFactor);
        if (configs != null && !configs.isEmpty()) topic.configs(configs);
        run(admin.createTopics(List.of(topic)).all());
    }

    List<String> listTopics() {
        return new java.util.ArrayList<>(get(admin.listTopics().names()));
    }

    TopicSummary describeTopic(String name) {
        TopicDescription desc = get(admin.describeTopics(List.of(name)).topicNameValues().get(name));
        var resource = new ConfigResource(ConfigResource.Type.TOPIC, name);
        var configEntries = get(admin.describeConfigs(List.of(resource)).all()).get(resource).entries();
        var configs = configEntries.stream()
                .filter(c -> !c.isDefault())
                .collect(Collectors.toMap(ConfigEntry::name, ConfigEntry::value));
        int replicationFactor = desc.partitions().isEmpty() ? 0 : desc.partitions().get(0).replicas().size();
        return new TopicSummary(name, desc.partitions().size(), replicationFactor, configs);
    }

    /** Alta incremental de configuración (retention.ms, cleanup.policy, etc.); no toca lo que no se envía. */
    void updateConfig(String name, Map<String, String> configs) {
        var resource = new ConfigResource(ConfigResource.Type.TOPIC, name);
        var ops = configs.entrySet().stream()
                .map(e -> new AlterConfigOp(new ConfigEntry(e.getKey(), e.getValue()), AlterConfigOp.OpType.SET))
                .toList();
        run(admin.incrementalAlterConfigs(Map.of(resource, ops)).all());
    }

    void deleteTopic(String name) {
        run(admin.deleteTopics(List.of(name)).all());
    }

    List<ConsumerGroupSummary> listConsumerGroups() {
        var groups = get(admin.listConsumerGroups().all());
        return groups.stream().map(g -> new ConsumerGroupSummary(g.groupId(), g.state().map(Object::toString).orElse("DESCONOCIDO"), null)).toList();
    }

    ConsumerGroupSummary describeConsumerGroup(String groupId) {
        var desc = get(admin.describeConsumerGroups(List.of(groupId)).all()).get(groupId);
        if (desc == null) throw notFound("Consumer group", groupId);
        var offsets = get(admin.listConsumerGroupOffsets(groupId).partitionsToOffsetAndMetadata()).entrySet().stream()
                .collect(Collectors.toMap(e -> e.getKey().partition(), e -> e.getValue().offset()));
        var byPartition = offsets.entrySet().stream()
                .collect(Collectors.toMap(e -> "partition-" + e.getKey(), Map.Entry::getValue));
        return new ConsumerGroupSummary(groupId, desc.state().toString(), byPartition);
    }

    private <T> T get(KafkaFuture<T> future) {
        try {
            return future.get(TIMEOUT_S, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            throw translate(e.getCause(), null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "KAFKA_ERROR", "Operación interrumpida");
        } catch (TimeoutException e) {
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "KAFKA_TIMEOUT", "El broker no respondió a tiempo");
        }
    }

    private void run(KafkaFuture<Void> future) {
        get(future);
    }

    private static ApiException translate(Throwable cause, String name) {
        if (cause instanceof TopicExistsException) {
            return new ApiException(HttpStatus.CONFLICT, "TOPIC_EXISTS", cause.getMessage());
        }
        if (cause instanceof UnknownTopicOrPartitionException) {
            return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Tópico inexistente");
        }
        return new ApiException(HttpStatus.BAD_REQUEST, "KAFKA_ERROR", cause == null ? "Error de Kafka" : cause.getMessage());
    }

    private static ApiException notFound(String what, String name) {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", what + " no encontrado: " + name);
    }
}
