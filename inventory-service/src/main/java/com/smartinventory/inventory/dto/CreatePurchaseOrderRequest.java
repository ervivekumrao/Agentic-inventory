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

package com.smartinventory.inventory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreatePurchaseOrderRequest(
        @NotBlank(message = "Order number is mandatory")
        @Size(max = 100, message = "Order number must not exceed 100 characters")
        @Pattern(regexp = "^[A-Za-z0-9._\\-/]{1,100}$", message = "Order number may contain only letters, digits, '.', '_', '-', and '/'")
        String orderNumber,

        @NotBlank(message = "Supplier code is mandatory")
        @Size(max = 100, message = "Supplier code must not exceed 100 characters")
        @Pattern(regexp = "^[A-Za-z0-9._\\-]{1,100}$", message = "Supplier code may contain only letters, digits, '.', '_' and '-'")
        String supplierCode,

        @NotEmpty(message = "Items list cannot be empty")
        @Size(max = 100, message = "Cannot exceed 100 items per purchase order")
        List<@Valid OrderItemRequest> items
) {
    public record OrderItemRequest(
            @NotBlank(message = "SKU is mandatory")
            @Size(max = 100, message = "SKU length must not exceed 100 characters")
            @Pattern(regexp = "^[A-Za-z0-9._\\-/]{1,100}$", message = "SKU may contain only letters, digits, '.', '_', '-', and '/'")
            String sku,

            @Min(value = 1, message = "Ordered quantity must be positive")
            int orderedQuantity,

            double unitCost
    ) {}
}
