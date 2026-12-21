"""
玩家语义记忆存储（Premium 专用）。

与领域知识库（retriever.py 里的 collection）分离：这里用独立的 ChromaDB collection
存储「每个玩家的历史对话」，支持按语义相似度召回相关内容，让鲸鱼娘能在对话中
「想起」很久以前说过、但语义相关的往事。

- remember(player_id, role, content)：把一条消息写入记忆（带玩家 id 元数据）。
- recall(player_id, query, top_k)：按语义召回与该玩家相关、与 query 相似的历史消息。

复用 embeddings.get_embed_model() 的 BGE-M3 做嵌入，避免重复加载模型。
"""
from __future__ import annotations

import logging
import time
import uuid

import chromadb

import config
from embeddings import get_embed_model

logger = logging.getLogger("memory_store")

_MEMORY_COLLECTION = "player_memory"

_client: chromadb.Client | None = None
_collection = None


def _connect() -> chromadb.Client:
    global _client
    if _client is None:
        config.DB_DIR.mkdir(parents=True, exist_ok=True)
        _client = chromadb.PersistentClient(path=str(config.DB_DIR))
    return _client


def _get_collection():
    global _collection
    if _collection is None:
        _collection = _connect().get_or_create_collection(
            name=_MEMORY_COLLECTION,
            metadata={"hnsw:space": "cosine"},
        )
    return _collection


def remember(player_id: str, role: str, content: str) -> dict:
    """写入一条玩家记忆。role: user / assistant。"""
    content = (content or "").strip()
    if not content:
        return {"ok": True, "stored": False}

    model = get_embed_model()
    vector = model.encode([content], normalize_embeddings=True).tolist()

    collection = _get_collection()
    doc_id = f"{player_id}:{uuid.uuid4().hex}"
    collection.add(
        ids=[doc_id],
        embeddings=vector,
        documents=[content],
        metadatas=[{
            "player_id": player_id,
            "role": role,
            "ts": int(time.time()),
        }],
    )
    return {"ok": True, "stored": True, "id": doc_id}


def recall(player_id: str, query: str, top_k: int = 5) -> list[dict]:
    """按语义召回该玩家与 query 最相似的历史消息。"""
    query = (query or "").strip()
    if not query:
        return []

    collection = _get_collection()
    count = collection.count()
    if count == 0:
        return []

    model = get_embed_model()
    q_vec = model.encode([query], normalize_embeddings=True).tolist()

    res = collection.query(
        query_embeddings=q_vec,
        n_results=min(top_k, count),
        where={"player_id": player_id},
        include=["documents", "metadatas", "distances"],
    )

    hits = []
    ids = res.get("ids") or [[]]
    docs = res.get("documents") or [[]]
    metas = res.get("metadatas") or [[]]
    dists = res.get("distances") or [[]]

    for uid, doc, meta, dist in zip(ids[0], docs[0], metas[0], dists[0]):
        hits.append({
            "id": uid,
            "content": doc,
            "role": (meta or {}).get("role", ""),
            "ts": (meta or {}).get("ts", 0),
            "similarity": round(1.0 - float(dist), 4),
        })
    return hits


def count(player_id: str | None = None) -> int:
    """记忆条数（可按玩家过滤）。"""
    try:
        collection = _get_collection()
        if player_id:
            return len(collection.get(where={"player_id": player_id}).get("ids") or [])
        return collection.count()
    except Exception as exc:  # pragma: no cover
        logger.warning("统计记忆失败：%s", exc)
        return 0
