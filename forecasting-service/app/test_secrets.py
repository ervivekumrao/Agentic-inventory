# Copyright (c) 2026 Vivek Umrao.
# Licensed under the Apache License, Version 2.0.

import os
from app.secrets import get_secret

def test_file_wins_when_set(tmp_path, monkeypatch):
    secret_file = tmp_path / "forecasting_key.txt"
    secret_file.write_text("secret-from-file-999\n", encoding="utf-8")

    monkeypatch.setenv("FORECASTING_API_KEY", "direct-env-key")
    monkeypatch.setenv("FORECASTING_API_KEY_FILE", str(secret_file))

    assert get_secret("FORECASTING_API_KEY") == "secret-from-file-999"

def test_fallback_when_file_not_set(monkeypatch):
    monkeypatch.setenv("FORECASTING_API_KEY", "direct-env-key")
    monkeypatch.delenv("FORECASTING_API_KEY_FILE", raising=False)

    assert get_secret("FORECASTING_API_KEY") == "direct-env-key"

def test_default_when_neither_set(monkeypatch):
    monkeypatch.delenv("FORECASTING_API_KEY", raising=False)
    monkeypatch.delenv("FORECASTING_API_KEY_FILE", raising=False)

    assert get_secret("FORECASTING_API_KEY", default="default-key") == "default-key"
