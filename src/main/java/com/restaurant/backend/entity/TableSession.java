package com.restaurant.backend.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A dine-in table session grouping all orders placed at a table until the bill
 * is settled. A table is occupied while it has an active session.
 */
@Entity
@Table(name = "table_sessions", indexes = {
        @Index(name = "idx_table_sessions_table", columnList = "table_id"),
        @Index(name = "idx_table_sessions_status", columnList = "status")
})
public class TableSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "table_id", nullable = false)
    private RestaurantTable table;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TableSessionStatus status = TableSessionStatus.OPEN;

    @Column(nullable = false)
    private LocalDateTime openedAt;

    private LocalDateTime closedAt;

    @Column(precision = 10, scale = 2)
    private BigDecimal settledAmount;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private PaymentMethod settlementMethod;

    @Column(length = 80)
    private String settlementReference;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public RestaurantTable getTable() { return table; }
    public void setTable(RestaurantTable table) { this.table = table; }
    public TableSessionStatus getStatus() { return status; }
    public void setStatus(TableSessionStatus status) { this.status = status; }
    public LocalDateTime getOpenedAt() { return openedAt; }
    public void setOpenedAt(LocalDateTime openedAt) { this.openedAt = openedAt; }
    public LocalDateTime getClosedAt() { return closedAt; }
    public void setClosedAt(LocalDateTime closedAt) { this.closedAt = closedAt; }
    public BigDecimal getSettledAmount() { return settledAmount; }
    public void setSettledAmount(BigDecimal settledAmount) { this.settledAmount = settledAmount; }
    public PaymentMethod getSettlementMethod() { return settlementMethod; }
    public void setSettlementMethod(PaymentMethod settlementMethod) { this.settlementMethod = settlementMethod; }
    public String getSettlementReference() { return settlementReference; }
    public void setSettlementReference(String settlementReference) { this.settlementReference = settlementReference; }

    @PrePersist
    protected void onCreate() {
        if (openedAt == null) {
            openedAt = LocalDateTime.now();
        }
    }
}
