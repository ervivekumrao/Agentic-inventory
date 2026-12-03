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
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import net.devh.boot.grpc.server.service.GrpcService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;

@GrpcService
public class CatalogGrpcService extends CatalogServiceGrpc.CatalogServiceImplBase {

    private static final Logger log = LoggerFactory.getLogger(CatalogGrpcService.class);

    private final CatalogService catalogService;

    public CatalogGrpcService(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @Override
    public void getCatalogItem(GetCatalogItemRequest request, StreamObserver<GetCatalogItemResponse> responseObserver) {
        log.debug("gRPC GetCatalogItem for SKU: {}", request.getSku());
        Optional<Product> productOpt = catalogService.getProductBySku(request.getSku());

        if (productOpt.isPresent()) {
            Product p = productOpt.get();
            CatalogItemMessage itemMsg = CatalogItemMessage.newBuilder()
                    .setSku(p.getSku() != null ? p.getSku() : "")
                    .setName(p.getName() != null ? p.getName() : "")
                    .setCategory(p.getCategory() != null ? p.getCategory() : "")
                    .setPrice(p.getPrice() != null ? p.getPrice().doubleValue() : 0.0)
                    .setDescription(p.getDescription() != null ? p.getDescription() : "")
                    .build();

            responseObserver.onNext(GetCatalogItemResponse.newBuilder().setItem(itemMsg).build());
            responseObserver.onCompleted();
        } else {
            responseObserver.onError(Status.NOT_FOUND
                    .withDescription("Catalog item not found with SKU: " + request.getSku())
                    .asRuntimeException());
        }
    }

    @Override
    public void listCatalogItems(ListCatalogItemsRequest request, StreamObserver<ListCatalogItemsResponse> responseObserver) {
        log.debug("gRPC ListCatalogItems for category: {}, page: {}, size: {}", request.getCategory(), request.getPage(), request.getSize());
        int page = Math.max(0, request.getPage());
        int size = request.getSize() > 0 ? request.getSize() : 25;
        org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(page, size);

        org.springframework.data.domain.Page<Product> pagedProducts = catalogService.getProductsPaged(
                request.getCategory() != null && !request.getCategory().isBlank() ? request.getCategory() : null,
                pageable
        );

        ListCatalogItemsResponse.Builder responseBuilder = ListCatalogItemsResponse.newBuilder();
        for (Product p : pagedProducts.getContent()) {
            CatalogItemMessage itemMsg = CatalogItemMessage.newBuilder()
                    .setSku(p.getSku() != null ? p.getSku() : "")
                    .setName(p.getName() != null ? p.getName() : "")
                    .setCategory(p.getCategory() != null ? p.getCategory() : "")
                    .setPrice(p.getPrice() != null ? p.getPrice().doubleValue() : 0.0)
                    .setDescription(p.getDescription() != null ? p.getDescription() : "")
                    .build();
            responseBuilder.addItems(itemMsg);
        }
        responseBuilder.setTotalItems((int) pagedProducts.getTotalElements());

        responseObserver.onNext(responseBuilder.build());
        responseObserver.onCompleted();
    }
}
