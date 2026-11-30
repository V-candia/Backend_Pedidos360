package cl.duoc.pedidos360.kafkaadmin;

import java.util.Map;

/** offsetsByPartition viene null en el listado (listConsumerGroups); se llena al describir uno puntual. */
record ConsumerGroupSummary(String groupId, String state, Map<String, Long> offsetsByPartition) {}
