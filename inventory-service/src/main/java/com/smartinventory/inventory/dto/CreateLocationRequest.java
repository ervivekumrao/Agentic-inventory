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
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateLocationRequest(
        @NotBlank(message = "Location code is mandatory")
        @Size(max = 64, message = "Location code must not exceed 64 characters")
        @Pattern(regexp = "^[A-Za-z0-9._\\-]{1,64}$", message = "Location code may contain only letters, digits, '.', '_' and '-'")
        String code,

        @NotBlank(message = "Location name is mandatory")
        @Size(max = 128, message = "Location name must not exceed 128 characters")
        @Pattern(regexp = "^[A-Za-z0-9 ._'\\-/()&,#]{1,128}$", message = "Location name contains invalid characters")
        String name,

        @Size(max = 64, message = "Location type must not exceed 64 characters")
        @Pattern(regexp = "^[A-Za-z0-9 _\\-]*$", message = "Location type contains invalid characters")
        String type,

        @Min(value = 0, message = "Capacity cannot be negative")
        Integer capacity
) {}
