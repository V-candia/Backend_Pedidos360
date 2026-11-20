package cl.duoc.pedidos360.kafkaadmin;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

/** Administración de Kafka: crear, modificar y borrar tópicos; inspeccionar tópicos y consumer groups. Solo Admin. */
@RestController
@RequestMapping("/api/kafka")
@PreAuthorize("hasRole('Admin')")
public class KafkaAdminController {

    record TopicRequest(@NotBlank String name, @Min(1) int partitions, @Min(1) int replicationFactor,
                        Map<String, String> configs) {}

    record ConfigUpdateRequest(@NotEmpty Map<String, String> configs) {}

    private final KafkaAdminService service;

    KafkaAdminController(KafkaAdminService service) {
        this.service = service;
    }

    @PostMapping("/topics")
    @ResponseStatus(HttpStatus.CREATED)
    TopicRequest createTopic(@Valid @RequestBody TopicRequest r) {
        service.createTopic(r.name(), r.partitions(), r.replicationFactor(), r.configs());
        return r;
    }

    @GetMapping("/topics")
    List<String> listTopics() {
        return service.listTopics();
    }

    @GetMapping("/topics/{name}")
    TopicSummary describeTopic(@PathVariable String name) {
        return service.describeTopic(name);
    }

    /** Alta de retention.ms, cleanup.policy, etc. sobre un tópico ya existente. */
    @PutMapping("/topics/{name}/config")
    TopicSummary updateConfig(@PathVariable String name, @Valid @RequestBody ConfigUpdateRequest r) {
        service.updateConfig(name, r.configs());
        return service.describeTopic(name);
    }

    @DeleteMapping("/topics/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteTopic(@PathVariable String name) {
        service.deleteTopic(name);
    }

    @GetMapping("/consumer-groups")
    List<ConsumerGroupSummary> listConsumerGroups() {
        return service.listConsumerGroups();
    }

    @GetMapping("/consumer-groups/{groupId}")
    ConsumerGroupSummary describeConsumerGroup(@PathVariable String groupId) {
        return service.describeConsumerGroup(groupId);
    }
}
