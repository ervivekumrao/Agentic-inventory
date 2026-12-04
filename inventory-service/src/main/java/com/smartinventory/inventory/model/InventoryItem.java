/*
 * Copyright (c) 2026 Vivek Umrao.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.smartinventory.inventory.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.hibernate.annotations.SQLRestriction;

import java.time.Instant;

@Entity
@Table(name = "inventory_items", indexes = {
    @Index(name = "idx_sku", columnList = "sku", unique = true),
    @Index(name = "idx_inv_deleted_at", columnList = "deleted_at")
})
@SQLRestriction("deleted_at IS NULL")
public class InventoryItem {

    public static final int OVERSTOCK_THRESHOLD_MULTIPLIER = 5;
    public static final int OVERSTOCK_MIN_QUANTITY = 50;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    @NotBlank(message = "SKU is mandatory")
    private String sku;

    @Column(nullable = false)
    @NotNull(message = "Quantity is mandatory")
    @Min(value = 0, message = "Quantity cannot be negative")
    private Integer quantity;

    @Column(name = "reserved_quantity", nullable = false)
    @org.hibernate.annotations.ColumnDefault("0")
    private Integer reservedQuantity = 0;

    @Column(nullable = false)
    @NotNull(message = "Reorder threshold is mandatory")
    @Min(value = 0, message = "Reorder threshold cannot be negative")
    private Integer reorderThreshold = 10;

    @Column(nullable = false)
    private String warehouseLocation;

    @Version
    private Long version;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    private Instant updatedAt = Instant.now();

    public InventoryItem() {}

    public InventoryItem(String sku, Integer quantity, Integer reorderThreshold, String warehouseLocation) {
        this.sku = sku;
        this.quantity = quantity;
        this.reorderThreshold = reorderThreshold;
        this.warehouseLocation = warehouseLocation;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getSku() { return sku; }
    public void setSku(String sku) { this.sku = sku; }

    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer quantity) { this.quantity = quantity; }

    public Integer getReservedQuantity() { return reservedQuantity; }
    public void setReservedQuantity(Integer reservedQuantity) { this.reservedQuantity = reservedQuantity; }

    public Integer getReorderThreshold() { return reorderThreshold; }
    public void setReorderThreshold(Integer reorderThreshold) { this.reorderThreshold = reorderThreshold; }

    public String getWarehouseLocation() { return warehouseLocation; }
    public void setWarehouseLocation(String warehouseLocation) { this.warehouseLocation = warehouseLocation; }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    public Instant getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public boolean isOverstocked() {
        return quantity != null && reorderThreshold != null
                && quantity > (reorderThreshold * OVERSTOCK_THRESHOLD_MULTIPLIER)
                && quantity >= OVERSTOCK_MIN_QUANTITY;
    }

    @PreUpdate
    @PrePersist
    public void preUpdate() {
        this.updatedAt = Instant.now();
    }
}
