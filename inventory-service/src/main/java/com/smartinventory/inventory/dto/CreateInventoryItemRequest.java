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

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateInventoryItemRequest(
        @NotBlank(message = "SKU is mandatory")
        @Size(max = 100, message = "SKU length must not exceed 100 characters")
        @Pattern(regexp = "^[A-Za-z0-9._\\-/]{1,100}$", message = "SKU may contain only letters, digits, '.', '_', '-', and '/'")
        String sku,

        @NotNull(message = "Quantity is mandatory")
        @Min(value = 0, message = "Quantity cannot be negative")
        Integer quantity,

        @NotNull(message = "Reorder threshold is mandatory")
        @Min(value = 0, message = "Reorder threshold cannot be negative")
        Integer reorderThreshold,

        @NotBlank(message = "Warehouse location is mandatory")
        @Size(max = 100, message = "Warehouse location must not exceed 100 characters")
        @Pattern(regexp = "^[A-Za-z0-9 ._'\\-/()&,#]{1,100}$", message = "Warehouse location contains invalid characters")
        String warehouseLocation
) {}
