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

package com.ai.inventory.controller;

import com.ai.inventory.dto.CreateLocationRequest;
import com.ai.inventory.model.LocationEntity;
import com.ai.inventory.repository.LocationRepository;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(value = {"/api/v1/inventory/locations", "/api/inventory/locations"}, produces = MediaType.APPLICATION_JSON_VALUE)
public class LocationController {

    private static final Logger log = LoggerFactory.getLogger(LocationController.class);

    private final LocationRepository locationRepository;
    private final com.ai.inventory.service.AuditService auditService;

    public LocationController(LocationRepository locationRepository) {
        this(locationRepository, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public LocationController(
            LocationRepository locationRepository,
            @org.springframework.beans.factory.annotation.Autowired(required = false) com.ai.inventory.service.AuditService auditService) {
        this.locationRepository = locationRepository;
        this.auditService = auditService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'ENTRY_OPERATOR', 'USER')")
    public ResponseEntity<List<LocationEntity>> getAllLocations() {
        log.debug("GET /api/inventory/locations requested");
        List<LocationEntity> locations = locationRepository.findAll();
        return ResponseEntity.ok(locations);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<LocationEntity> createLocation(@Valid @RequestBody CreateLocationRequest req) {
        log.info("POST /api/inventory/locations requested for code: {}", req.code());
        if (locationRepository.existsByCode(req.code())) {
            log.warn("Attempted to create duplicate location for code: {}", req.code());
            throw new IllegalArgumentException("Location with code " + req.code() + " already exists.");
        }
        LocationEntity entity = new LocationEntity(req.code(), req.name(), req.type(), req.capacity());
        LocationEntity saved = locationRepository.save(entity);
        if (auditService != null) {
            var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            String actor = (auth != null && auth.getName() != null) ? auth.getName() : "system";
            auditService.logEvent(actor, "LOCATION_CREATED", "LOCATION", saved.getCode(), "Created location " + saved.getName());
        }
        log.info("Location created successfully with code: {}", saved.getCode());
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }
}
