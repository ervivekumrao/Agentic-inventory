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

package com.smartinventory.catalog.grpc;

import com.smartinventory.catalog.grpc.v1.*;
import com.smartinventory.catalog.model.Product;
import com.smartinventory.catalog.service.CatalogService;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogGrpcServiceTest {

    @Mock
    private CatalogService catalogService;

    private CatalogServiceGrpc.CatalogServiceBlockingStub blockingStub;

    @BeforeEach
    void setUp() throws Exception {
        String serverName = InProcessServerBuilder.generateName();

        CatalogGrpcService service = new CatalogGrpcService(catalogService);

        InProcessServerBuilder.forName(serverName)
                .directExecutor()
                .addService(service)
                .build()
                .start();

        blockingStub = CatalogServiceGrpc.newBlockingStub(
                InProcessChannelBuilder.forName(serverName).directExecutor().build()
        );
    }

    @Test
    void getCatalogItem_returnsItem_whenFound() {
        Product p = new Product();
        p.setSku("SKU-PROD");
        p.setName("Pro Device");
        p.setCategory("Hardware");
        p.setPrice(BigDecimal.valueOf(299.99));

        when(catalogService.getProductBySku("SKU-PROD")).thenReturn(Optional.of(p));

        GetCatalogItemResponse response = blockingStub.getCatalogItem(
                GetCatalogItemRequest.newBuilder().setSku("SKU-PROD").build()
        );

        assertNotNull(response);
        assertNotNull(response.getItem());
        assertEquals("SKU-PROD", response.getItem().getSku());
        assertEquals("Pro Device", response.getItem().getName());
        assertEquals(299.99, response.getItem().getPrice());
    }

    @Test
    void listCatalogItems_returnsPagedResponse() {
        Product p1 = new Product();
        p1.setSku("SKU-1");
        p1.setName("Prod 1");
        p1.setCategory("Electronics");
        p1.setPrice(BigDecimal.valueOf(100.0));

        Product p2 = new Product();
        p2.setSku("SKU-2");
        p2.setName("Prod 2");
        p2.setCategory("Electronics");
        p2.setPrice(BigDecimal.valueOf(200.0));

        when(catalogService.getProductsPaged(eq("Electronics"), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(p1, p2), PageRequest.of(0, 2), 2));

        ListCatalogItemsResponse response = blockingStub.listCatalogItems(
                ListCatalogItemsRequest.newBuilder()
                        .setCategory("Electronics")
                        .setPage(0)
                        .setSize(2)
                        .build()
        );

        assertNotNull(response);
        assertEquals(2, response.getItemsCount());
        assertEquals(2, response.getTotalItems());
        assertEquals("SKU-1", response.getItems(0).getSku());
    }

    @Test
    void grpcHealthService_servesHealthyWithoutAuthToken_whileCatalogRpcRequiresToken() throws Exception {
        String healthServerName = InProcessServerBuilder.generateName();
        io.grpc.protobuf.services.HealthStatusManager healthManager = new io.grpc.protobuf.services.HealthStatusManager();
        healthManager.setStatus("catalog.v1.CatalogService", io.grpc.health.v1.HealthCheckResponse.ServingStatus.SERVING);

        GrpcAuthServerInterceptor authInterceptor = new GrpcAuthServerInterceptor();
        org.springframework.test.util.ReflectionTestUtils.setField(authInterceptor, "expectedToken", "secret-token");

        InProcessServerBuilder.forName(healthServerName)
                .directExecutor()
                .addService(new CatalogGrpcService(catalogService))
                .addService(healthManager.getHealthService())
                .intercept(authInterceptor)
                .build()
                .start();

        io.grpc.ManagedChannel channel = InProcessChannelBuilder.forName(healthServerName).directExecutor().build();
        io.grpc.health.v1.HealthGrpc.HealthBlockingStub healthStub = io.grpc.health.v1.HealthGrpc.newBlockingStub(channel);
        io.grpc.health.v1.HealthCheckResponse healthRes = healthStub.check(
                io.grpc.health.v1.HealthCheckRequest.newBuilder().setService("catalog.v1.CatalogService").build()
        );
        assertEquals(io.grpc.health.v1.HealthCheckResponse.ServingStatus.SERVING, healthRes.getStatus());

        CatalogServiceGrpc.CatalogServiceBlockingStub unauthStub = CatalogServiceGrpc.newBlockingStub(channel);
        io.grpc.StatusRuntimeException ex = assertThrows(io.grpc.StatusRuntimeException.class, () ->
                unauthStub.getCatalogItem(GetCatalogItemRequest.newBuilder().setSku("SKU-1").build())
        );
        assertEquals(io.grpc.Status.Code.UNAUTHENTICATED, ex.getStatus().getCode());
        channel.shutdownNow();
    }
}
