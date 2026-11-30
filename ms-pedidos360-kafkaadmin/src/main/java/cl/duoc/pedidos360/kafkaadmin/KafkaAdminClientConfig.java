package cl.duoc.pedidos360.kafkaadmin;

import java.util.Map;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Spring Boot autoconfigura KafkaAdmin (helper propio), pero no expone el AdminClient crudo que se
 *  necesita para listar/describir/borrar tópicos y grupos; se declara a mano. */
@Configuration
class KafkaAdminClientConfig {
    @Bean(destroyMethod = "close")
    AdminClient adminClient(@Value("${spring.kafka.bootstrap-servers}") String bootstrapServers) {
        return AdminClient.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers));
    }
}
