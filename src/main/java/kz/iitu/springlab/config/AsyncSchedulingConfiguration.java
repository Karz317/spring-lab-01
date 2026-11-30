package kz.iitu.springlab.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * lab13: @Async uses Spring Boot's applicationTaskExecutor (spring.task.execution.*,
 * threads async-1..8, queue 50); @Scheduled uses the scheduler (threads sched-*).
 */
@Configuration
@EnableAsync
@EnableScheduling
public class AsyncSchedulingConfiguration {
}
