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

package com.smartinventory.catalog.service;

import com.smartinventory.catalog.model.Product;
import com.smartinventory.catalog.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class CatalogService {

    private static final Logger log = LoggerFactory.getLogger(CatalogService.class);

    private final ProductRepository productRepository;

    public CatalogService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    public List<Product> getAllProducts() {
        log.trace("Querying all products from repository");
        return productRepository.findAll();
    }

    public org.springframework.data.domain.Page<Product> getProductsPaged(String category, org.springframework.data.domain.Pageable pageable) {
        log.trace("Querying paged products for category: {}", category);
        if (category != null && !category.isBlank()) {
            return productRepository.findByCategory(category, pageable);
        }
        return productRepository.findAll(pageable);
    }

    public Optional<Product> getProductById(String id) {
        log.trace("Querying product by id: {}", id);
        return productRepository.findById(id);
    }

    public Optional<Product> getProductBySku(String sku) {
        log.trace("Querying product by SKU: {}", sku);
        return productRepository.findBySku(sku);
    }

    public List<Product> getProductsByCategory(String category) {
        log.trace("Querying products by category: {}", category);
        return productRepository.findByCategory(category);
    }

    public Product createProduct(Product product) {
        log.debug("Creating product with SKU: {}", product.getSku());
        if (productRepository.existsBySku(product.getSku())) {
            log.warn("Attempted to create duplicate product with SKU: {}", product.getSku());
            throw new IllegalArgumentException("Product with SKU " + product.getSku() + " already exists.");
        }
        product.setCreatedAt(Instant.now());
        product.setUpdatedAt(Instant.now());
        Product saved = productRepository.save(product);
        log.debug("Saved product with ID: {} and SKU: {}", saved.getId(), saved.getSku());
        return saved;
    }

    public List<Product> createProductsBulk(List<Product> products) {
        log.debug("Bulk creating {} products", products.size());
        Instant now = Instant.now();
        for (Product p : products) {
            if (p.getCreatedAt() == null) p.setCreatedAt(now);
            if (p.getUpdatedAt() == null) p.setUpdatedAt(now);
        }
        List<Product> saved = productRepository.saveAll(products);
        log.debug("Successfully bulk-saved {} products", saved.size());
        return saved;
    }

    public Product updateProduct(String id, Product productDetails) {
        log.debug("Updating product ID: {}", id);
        Product product = productRepository.findById(id)
                .orElseThrow(() -> {
                    log.warn("Product update failed, ID not found: {}", id);
                    return new IllegalArgumentException("Product not found with id: " + id);
                });

        product.setName(productDetails.getName());
        product.setDescription(productDetails.getDescription());
        product.setCategory(productDetails.getCategory());
        product.setPrice(productDetails.getPrice());
        product.setAttributes(productDetails.getAttributes());
        product.setUpdatedAt(Instant.now());

        Product updated = productRepository.save(product);
        log.debug("Updated product saved successfully for ID: {}", id);
        return updated;
    }

    public void deleteProduct(String id) {
        log.debug("Deleting product ID: {}", id);
        if (!productRepository.existsById(id)) {
            log.warn("Product delete failed, ID not found: {}", id);
            throw new IllegalArgumentException("Product not found with id: " + id);
        }
        productRepository.deleteById(id);
        log.debug("Deleted product ID: {} successfully", id);
    }
}
