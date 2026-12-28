#!/bin/bash
# Startet train.py mit Speichereinstellungen, ohne die ein langer Lauf auf dem Prozessor bei 8 GB abbricht.
J=/usr/lib/x86_64-linux-gnu/libjemalloc.so.2; [ -e $J ] && export LD_PRELOAD=$J MALLOC_CONF=dirty_decay_ms:1000,muzzy_decay_ms:1000
export MALLOC_ARENA_MAX=1 MALLOC_TRIM_THRESHOLD_=0 MALLOC_MMAP_THRESHOLD_=65536 ONEDNN_PRIMITIVE_CACHE_CAPACITY=160 LRU_CACHE_CAPACITY=160 TOKENIZERS_PARALLELISM=false
exec python "$(dirname "$0")/${SKRIPT:-train.py}" "$@"
