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

package com.ai.catalog.grpc;

import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.Status;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GrpcAuthServerInterceptorTest {

    private static final Metadata.Key<String> TOKEN_KEY =
            Metadata.Key.of("X-Internal-Token", Metadata.ASCII_STRING_MARSHALLER);

    private static MethodDescriptor<byte[], byte[]> method(String fullName) {
        MethodDescriptor.Marshaller<byte[]> marshaller = new MethodDescriptor.Marshaller<>() {
            @Override
            public InputStream stream(byte[] value) {
                return new ByteArrayInputStream(value);
            }

            @Override
            public byte[] parse(InputStream stream) {
                return new byte[0];
            }
        };
        return MethodDescriptor.<byte[], byte[]>newBuilder()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName(fullName)
                .setRequestMarshaller(marshaller)
                .setResponseMarshaller(marshaller)
                .build();
    }

    @Test
    @SuppressWarnings("unchecked")
    void rejectsMissingWrongAndBlankConfiguredToken() {
        GrpcAuthServerInterceptor interceptor = new GrpcAuthServerInterceptor();
        ReflectionTestUtils.setField(interceptor, "expectedToken", "secret-123");

        ServerCall<byte[], byte[]> call = mock(ServerCall.class);
        when(call.getMethodDescriptor()).thenReturn(method("catalog.v1.CatalogService/GetProductBySku"));
        ServerCallHandler<byte[], byte[]> next = mock(ServerCallHandler.class);

        interceptor.interceptCall(call, new Metadata(), next);
        ArgumentCaptor<Status> statusCaptor = ArgumentCaptor.forClass(Status.class);
        verify(call).close(statusCaptor.capture(), any());
        assertEquals(Status.Code.UNAUTHENTICATED, statusCaptor.getValue().getCode());
        verify(next, never()).startCall(any(), any());

        ReflectionTestUtils.setField(interceptor, "expectedToken", "   ");
        ServerCall<byte[], byte[]> callBlank = mock(ServerCall.class);
        when(callBlank.getMethodDescriptor()).thenReturn(method("catalog.v1.CatalogService/GetProductBySku"));
        interceptor.interceptCall(callBlank, new Metadata(), next);
        verify(callBlank).close(any(Status.class), any());
        verify(next, never()).startCall(any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void allowsMatchingTokenAndHealthProbe() {
        GrpcAuthServerInterceptor interceptor = new GrpcAuthServerInterceptor();
        ReflectionTestUtils.setField(interceptor, "expectedToken", "secret-123");

        ServerCall<byte[], byte[]> call = mock(ServerCall.class);
        when(call.getMethodDescriptor()).thenReturn(method("catalog.v1.CatalogService/GetProductBySku"));
        ServerCallHandler<byte[], byte[]> next = mock(ServerCallHandler.class);
        Metadata headers = new Metadata();
        headers.put(TOKEN_KEY, "secret-123");

        interceptor.interceptCall(call, headers, next);
        verify(next).startCall(call, headers);

        ServerCall<byte[], byte[]> healthCall = mock(ServerCall.class);
        when(healthCall.getMethodDescriptor()).thenReturn(method("grpc.health.v1.Health/Check"));
        Metadata healthHeaders = new Metadata();
        interceptor.interceptCall(healthCall, healthHeaders, next);
        verify(next).startCall(healthCall, healthHeaders);
    }
}
