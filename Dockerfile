FROM python:3.11-slim
WORKDIR /app
RUN pip install fastapi uvicorn sentence-transformers torch --extra-index-url https://download.pytorch.org/whl/cpu
COPY server.py .
EXPOSE 8008
CMD ["uvicorn", "server:app", "--host", "0.0.0.0", "--port", "8008"]
