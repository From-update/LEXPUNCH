package com.lexiontech.lexpunch.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "subscription_plans")
public class SubscriptionPlanEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "monthly_price_inr", precision = 12, scale = 2)
    private BigDecimal monthlyPriceInr;

    @Column(name = "per_active_employee_inr", precision = 10, scale = 2)
    private BigDecimal perActiveEmployeeInr;

    @Column(name = "max_employees")
    private Integer maxEmployees;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<String> features;

    @Column(name = "is_custom", nullable = false)
    private boolean custom = false;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public UUID getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public BigDecimal getMonthlyPriceInr() { return monthlyPriceInr; }
    public BigDecimal getPerActiveEmployeeInr() { return perActiveEmployeeInr; }
    public Integer getMaxEmployees() { return maxEmployees; }
    public List<String> getFeatures() { return features; }
    public boolean isCustom() { return custom; }
    public boolean isActive() { return active; }
}
