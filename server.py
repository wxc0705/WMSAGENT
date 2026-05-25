from fastapi import FastAPI
from pydantic import BaseModel
from sentence_transformers import CrossEncoder
from typing import List
import logging

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)

app = FastAPI()

logger.info("正在下载/加载 BCE-Reranker 模型（首次约 1.1GB）...")
model = CrossEncoder("maidalun1020/bce-reranker-base_v1")
logger.info("模型加载完成")


class ReRankRequest(BaseModel):
    model: str = "bce-reranker-base_v1"
    query: str
    documents: List[str]


class ReRankResult(BaseModel):
    index: int
    relevance_score: float


class ReRankResponse(BaseModel):
    results: List[ReRankResult]


@app.post("/v1/rerank")
async def rerank(req: ReRankRequest):
    pairs = [[req.query, doc] for doc in req.documents]
    scores = model.predict(pairs).tolist()
    results = [ReRankResult(index=i, relevance_score=s) for i, s in enumerate(scores)]
    return ReRankResponse(results=results)


@app.get("/health")
async def health():
    return {"status": "ok"}
