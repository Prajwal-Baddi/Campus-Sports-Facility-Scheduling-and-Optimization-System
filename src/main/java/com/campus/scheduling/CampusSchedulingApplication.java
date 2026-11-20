package com.campus.scheduling;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point of the Campus Sports Facility Scheduling and Optimization System.
 *
 * <p>The application is a single deployable unit composed of four logical engines
 * (modules, not microservices):</p>
 * <ul>
 *   <li><b>E1 — Web Interaction &amp; Access Control Engine</b> ({@code engine.wt})</li>
 *   <li><b>E2 — Resource Allocation and Optimization</b> ({@code engine.daa})</li>
 *   <li><b>E3 — Concurrency and Resource Management</b> ({@code engine.os})</li>
 *   <li><b>E4 — Scheduling Data and Transaction Management</b> ({@code engine.dbms})</li>
 * </ul>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class CampusSchedulingApplication {

    public static void main(String[] args) {
        SpringApplication.run(CampusSchedulingApplication.class, args);
    }
}