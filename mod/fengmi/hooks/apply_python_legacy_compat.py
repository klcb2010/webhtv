#!/usr/bin/env python3
"""Make the Fengmi Python runtime accept legacy CatVod scripts.

The 5.8.9 Python runtime requires exported Spider classes to inherit from
base.spider.Spider. Fish-shell-era scripts commonly declare a plain
`class Spider:` instead. Wrap those classes with a bridge subclass while
preserving the old instance state, methods and modern runtime helpers.
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = ROOT / "chaquo/src/main/python/runtime/loader.py"
RUNTIME_GRADLE = ROOT / "runtime/build.gradle"

OLD = '''    def spider(self, name=None):
        from base.spider import Spider

        name = self.entry if name is None else self._name(name)
        module = self.load_module(name)
        cls = getattr(module, "Spider", None)
        if not isinstance(cls, type) or cls is Spider or not issubclass(cls, Spider):
            raise TypeError("Python source must export a Spider subclass")
        cls.runtime = self
        cls.siteKey = self.site_key
        return self.bind(cls())
'''

NEW = '''    @staticmethod
    def _legacy_spider_adapter(legacy, base):
        """Adapt a pre-v4 Spider class without changing its source code."""
        methods = tuple(
            name for name in base.__dict__
            if not name.startswith("_") and callable(getattr(legacy, name, None))
        )

        def initialize(self):
            base.__init__(self)
            instance = legacy()
            object.__setattr__(self, "_legacy", instance)
            if not hasattr(instance, "extend"):
                instance.extend = self.extend
            for attribute in ("runtime", "siteKey"):
                if hasattr(self, attribute):
                    setattr(instance, attribute, getattr(self, attribute))

        def get_attribute(self, name):
            instance = object.__getattribute__(self, "_legacy")
            return getattr(instance, name)

        def set_attribute(self, name, value):
            object.__setattr__(self, name, value)
            instance = self.__dict__.get("_legacy")
            if instance is not None and name != "_legacy":
                setattr(instance, name, value)

        def delegate(name):
            def call(self, *args, **kwargs):
                return getattr(self._legacy, name)(*args, **kwargs)
            call.__name__ = name
            return call

        namespace = {
            "__init__": initialize,
            "__getattr__": get_attribute,
            "__setattr__": set_attribute,
            "__module__": legacy.__module__,
            "__doc__": getattr(legacy, "__doc__", None),
        }
        for name in methods:
            namespace[name] = delegate(name)
        if not callable(getattr(legacy, "proxy", None)) and callable(getattr(legacy, "localProxy", None)):
            namespace["proxy"] = delegate("localProxy")
        return type("LegacySpiderAdapter", (base,), namespace)

    def spider(self, name=None):
        from base.spider import Spider

        name = self.entry if name is None else self._name(name)
        module = self.load_module(name)
        cls = getattr(module, "Spider", None)
        if not isinstance(cls, type) or cls is Spider:
            raise TypeError("Python source must export a Spider class")
        if not issubclass(cls, Spider):
            cls = self._legacy_spider_adapter(cls, Spider)
        cls.runtime = self
        cls.siteKey = self.site_key
        return self.bind(cls())
'''

def main() -> None:
    if not TARGET.is_file():
        raise SystemExit(f"[python-compat] ERROR: missing {TARGET}")
    source = TARGET.read_text(encoding="utf-8")
    if "def _legacy_spider_adapter" not in source:
        if OLD not in source:
            raise SystemExit("[python-compat] ERROR: expected Python runtime Spider loader not found")
        TARGET.write_text(source.replace(OLD, NEW, 1), encoding="utf-8")
        print("[python-compat] installed legacy Spider adapter in Python runtime")
    else:
        print("[python-compat] legacy Spider adapter already installed")

    if not RUNTIME_GRADLE.is_file():
        raise SystemExit(f"[python-compat] ERROR: missing {RUNTIME_GRADLE}")
    gradle = RUNTIME_GRADLE.read_text(encoding="utf-8")
    marker = "exclude group: 'org.jetbrains', module: 'annotations'"
    if marker not in gradle:
        old_dependency = '    if (engine != null) implementation project(":${engine}")\n'
        new_dependency = '''    if (engine != null) implementation(project(":${engine}")) {
        if (module == 'python') exclude group: 'org.jetbrains', module: 'annotations'
    }
'''
        if old_dependency not in gradle:
            raise SystemExit("[python-compat] ERROR: Python runtime dependency anchor not found")
        RUNTIME_GRADLE.write_text(gradle.replace(old_dependency, new_dependency, 1), encoding="utf-8")
        print("[python-compat] excluded duplicate JetBrains annotations from Python runtime")
    else:
        print("[python-compat] Python runtime annotations exclusion already installed")


if __name__ == "__main__":
    main()
