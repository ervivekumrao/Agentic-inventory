# Copyright (c) 2026 Vivek Umrao.
# Licensed under the Apache License, Version 2.0.

import os
from typing import Optional

def get_secret(name: str, default: Optional[str] = None) -> Optional[str]:
    """
    Retrieves secret value from environment.
    If {name}_FILE is set and points to an existing file, reads and returns its trimmed content.
    Otherwise falls back to os.getenv(name, default).
    """
    file_path = os.getenv(f"{name}_FILE")
    if file_path and os.path.isfile(file_path):
        try:
            with open(file_path, "r", encoding="utf-8") as f:
                return f.read().strip()
        except Exception:
            pass
    return os.getenv(name, default)
