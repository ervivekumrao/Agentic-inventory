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

package com.smartinventory.inventory.config;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReservationAdmissionFilterTest {

    private ReservationProperties props;
    private ReservationAdmissionFilter filter;

    @BeforeEach
    void setUp() {
        props = new ReservationProperties();
        props.setMaxConcurrent(20);
        props.setPerSkuMaxConcurrent(10);
        filter = new ReservationAdmissionFilter(props, null);
    }

    @Test
    @DisplayName("Non-reservation endpoints bypass filter without admission control")
    void testNonReservationEndpointsBypassFilter() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/inventory");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain, times(1)).doFilter(request, response);
        assertEquals(200, response.getStatus());
    }

    @Test
    @DisplayName("40 concurrent reservation requests on a single SKU: 10 allowed, remainder get 429 Too Many Requests")
    void testReservationAdmissionControlCongestion() throws InterruptedException {
        int totalRequests = 40;
        ExecutorService executor = Executors.newFixedThreadPool(totalRequests);
        CountDownLatch holdLatch = new CountDownLatch(1);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(totalRequests);

        AtomicInteger allowedCount = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);
        List<MockHttpServletResponse> responses = Collections.synchronizedList(new ArrayList<>());

        for (int i = 0; i < totalRequests; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/inventory/reservations");
                    request.setParameter("sku", "SKU-HOT");
                    MockHttpServletResponse response = new MockHttpServletResponse();

                    FilterChain chain = (req, res) -> {
                        allowedCount.incrementAndGet();
                        try {
                            holdLatch.await();
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    };

                    filter.doFilter(request, response, chain);
                    responses.add(response);

                    if (response.getStatus() == 429) {
                        rejectedCount.incrementAndGet();
                    }
                } catch (Exception ex) {
                    fail("Unexpected filter exception: " + ex.getMessage());
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        Thread.sleep(600);
        holdLatch.countDown();
        doneLatch.await();
        executor.shutdown();

        assertEquals(10, allowedCount.get(), "Exactly perSkuMaxConcurrent (10) requests should be allowed concurrently");
        assertEquals(30, rejectedCount.get(), "Remaining 30 requests should be rejected with HTTP 429");

        for (MockHttpServletResponse resp : responses) {
            if (resp.getStatus() == 429) {
                assertEquals("1", resp.getHeader("Retry-After"));
                try {
                    assertTrue(resp.getContentAsString().contains("RESERVATION_CONGESTION"));
                } catch (Exception ignored) {}
            }
        }
    }
}
