# Copyright (c) 2026 Vivek Umrao.
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

FROM python:3.11-slim
WORKDIR /app
RUN apt-get update && apt-get upgrade -y && rm -rf /var/lib/apt/lists/*
RUN groupadd -r appgroup && useradd -r -u 10001 -g appgroup appuser
COPY requirements.txt .
RUN grep -vE '^pytest' requirements.txt > /tmp/requirements-prod.txt && \
    pip install --no-cache-dir --upgrade pip "wheel>=0.46.3" && \
    pip install --no-cache-dir -r /tmp/requirements-prod.txt && \
    pip install --no-cache-dir --upgrade "setuptools>=80.10.2" && \
    pip uninstall -y pip && \
    rm -rf /tmp/requirements-prod.txt /usr/local/lib/python*/ensurepip /usr/lib/python*/ensurepip /usr/local/lib/python*/site-packages/*.dist-info/sboms /root/.cache
COPY app ./app
COPY data ./data
COPY train_classifier.py .
COPY healthcheck.py .
COPY proto /app/proto
RUN python -m grpc_tools.protoc -I/app/proto/forecasting/v1 -I/app/proto --python_out=/app/app --grpc_python_out=/app/app /app/proto/forecasting/v1/forecasting.proto
RUN chown -R appuser:appgroup /app
USER 10001
EXPOSE 8083 9083
HEALTHCHECK --interval=30s --timeout=5s --start-period=15s --retries=3 \
  CMD python /app/healthcheck.py || exit 1
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8083"]
