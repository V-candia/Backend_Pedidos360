package cl.duoc.pedidos360.kafkaadmin;

import java.util.Map;

record TopicSummary(String name, int partitions, int replicationFactor, Map<String, String> configs) {}
