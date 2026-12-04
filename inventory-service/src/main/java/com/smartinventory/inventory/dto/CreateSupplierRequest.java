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

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateSupplierRequest(
        @NotBlank(message = "Supplier code is mandatory")
        @Size(max = 100, message = "Supplier code must not exceed 100 characters")
        @Pattern(regexp = "^[A-Za-z0-9._\\-]{1,100}$", message = "Supplier code may contain only letters, digits, '.', '_' and '-'")
        String code,

        @NotBlank(message = "Supplier name is mandatory")
        @Size(max = 200, message = "Supplier name must not exceed 200 characters")
        @Pattern(regexp = "^[A-Za-z0-9 ._'\\-/()&,#]{1,200}$", message = "Supplier name contains invalid characters")
        String name,

        @Size(max = 255, message = "Contact email must not exceed 255 characters")
        @Email(message = "Contact email must be a valid email address")
        String contactEmail,

        @Min(value = 1, message = "Lead time days must be positive")
        Integer leadTimeDays
) {}
