# AI Refund Agent (Spring Boot + Spring AI + Ollama + Redis)

An agentic customer support and refund automation system built with **Java 21**, **Spring Boot**, **Spring AI**, **Ollama**, and **Redis Stack**. The agent answers policy queries using metadata-filtered RAG, validates order eligibility via tool calling, prevents duplicate payouts with Redis distributed locks, and routes high-value refunds (above ₹10,000) through a Human-in-the-Loop (HITL) supervisor approval workflow.

---

## Architecture & Key Features

- **Metadata-Filtered RAG (`PolicyIngestionService` & `PolicyTools`):**
    - Parses policy documents (`PDF`, `DOCX`, `TXT`, `MD`) using **Apache Tika** and splits them into overlapping token chunks.
    - Generates local embeddings with Ollama (`nomic-embed-text`) and stores them in **RedisVectorStore** with RediSearch tag filters (`country`, `category`, `sourceFile`).
- **Agentic `@Tool` Execution (`RefundTools`):**
    - Evaluates order eligibility against policy exclusions (e.g., Zomato Gold memberships, deleted orders, missing photo proof).
    - Enforces idempotency using Redis `SETNX` locks (`refund:lock:{orderId}`) so duplicate refunds cannot be triggered.
- **Human-in-the-Loop Supervisor Queue (`RefundApprovalStore` & `RefundApprovalController`):**
    - Automatically holds any refund exceeding **₹10,000**, creates an approval ticket (`APR-...`) in Redis, and awaits supervisor approval or rejection before executing payout.
- **Persistent Multi-Turn Memory (`RedisChatMemory`):**
    - Stores per-session conversation history in Redis lists with a 2-hour TTL so the agent remembers Order IDs and confirmations across turns.
- **Built-In Web UI (`index.html`):**
    - Single-page interface served at `http://localhost:8080` with tabs for **Customer Support Chat**, **Supervisor Approvals**, and **Policy Knowledge Base** management.

---

## Tech Stack

- **Backend:** Java 21, Spring Boot 3.4+, Spring AI 1.0.0
- **LLM & Embeddings:** Ollama (`llama3.1` for tool calling & chat, `nomic-embed-text` for embeddings)
- **Database & Vector Store:** Redis Stack (RediSearch + Redis Data Structures)
- **Document Parsing:** Apache Tika (`spring-ai-tika-document-reader`)
- **Frontend:** HTML5, CSS3, Vanilla JavaScript

---

## Quick Start

### 1. Start Redis Stack
```bash
docker run -d --name redis-stack -p 6379:6379 -p 8001:8001 redis/redis-stack:latest