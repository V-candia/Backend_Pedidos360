package cl.duoc.pedidos360.kafkaadmin;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Collection;
import java.util.concurrent.ExecutionException;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.CreateTopicsResult;
import org.apache.kafka.common.KafkaFuture;
import org.apache.kafka.common.errors.TopicExistsException;
import org.apache.kafka.common.errors.UnknownTopicOrPartitionException;
import org.junit.jupiter.api.Test;

import cl.duoc.pedidos360.common.ApiException;

class KafkaAdminServiceTest {
    private final AdminClient admin = mock(AdminClient.class);
    private final KafkaAdminService service = new KafkaAdminService(admin);

    @Test
    @SuppressWarnings("unchecked")
    void crearTopicoExistenteSeTraduceA409() throws Exception {
        var result = mock(CreateTopicsResult.class);
        KafkaFuture<Void> future = mock(KafkaFuture.class);
        when(admin.createTopics(any())).thenReturn(result);
        when(result.all()).thenReturn(future);
        when(future.get(anyLong(), any())).thenThrow(new ExecutionException(new TopicExistsException("ya existe")));

        ApiException ex = assertThrows(ApiException.class, () -> service.createTopic("x", 1, 1, null));
        org.junit.jupiter.api.Assertions.assertEquals(409, ex.status.value());
    }

    @Test
    @SuppressWarnings("unchecked")
    void borrarTopicoInexistenteSeTraduceA404() throws Exception {
        var result = mock(org.apache.kafka.clients.admin.DeleteTopicsResult.class);
        KafkaFuture<Void> future = mock(KafkaFuture.class);
        when(admin.deleteTopics(any(Collection.class))).thenReturn(result);
        when(result.all()).thenReturn(future);
        when(future.get(anyLong(), any())).thenThrow(new ExecutionException(new UnknownTopicOrPartitionException("no existe")));

        ApiException ex = assertThrows(ApiException.class, () -> service.deleteTopic("fantasma"));
        org.junit.jupiter.api.Assertions.assertEquals(404, ex.status.value());
    }
}
