#!/usr/bin/env python3
"""Spike for T002: one call each against an OpenAI-compatible endpoint (RegioAI).

Reads HOPPS_LLM_BASE_URL, HOPPS_LLM_API_KEY and HOPPS_LLM_MODEL from the given .env file (default: .env).
Checks: GET /models, plain chat, streaming, response_format with a JSON schema, and the tools parameter.
Prints a short result per check; the key is never printed.

Usage: python3 -I dev/regioai_spike.py [.env] [model ...]
"""
import json
import sys
import time
import urllib.error
import urllib.request


def load_env(path):
    values = {}
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                key, _, value = line.partition("=")
                values[key.strip()] = value.strip().strip('"').strip("'")
    return values


def call(base, key, path, body=None, stream=False):
    req = urllib.request.Request(
        base.rstrip("/") + path,
        data=json.dumps(body).encode() if body is not None else None,
        headers={"Authorization": f"Bearer {key}", "Content-Type": "application/json"},
        method="POST" if body is not None else "GET",
    )
    start = time.time()
    try:
        with urllib.request.urlopen(req, timeout=120) as resp:
            if stream:
                chunks = [line.decode().strip() for line in resp if line.strip()]
                return resp.status, chunks, time.time() - start
            return resp.status, json.loads(resp.read()), time.time() - start
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode()[:500], time.time() - start


def report(name, status, detail, seconds):
    print(f"[{'ok' if status == 200 else 'FAIL'}] {name}: HTTP {status}, {seconds:.1f}s\n      {detail}")


def main():
    env = load_env(sys.argv[1] if len(sys.argv) > 1 else ".env")
    base, key = env.get("HOPPS_LLM_BASE_URL"), env.get("HOPPS_LLM_API_KEY")
    models = sys.argv[2:] or [env.get("HOPPS_LLM_MODEL")]
    if not base or not key or not all(models):
        sys.exit("HOPPS_LLM_BASE_URL, HOPPS_LLM_API_KEY and HOPPS_LLM_MODEL (or model arguments) are required")

    status, body, secs = call(base, key, "/models")
    ids = [m.get("id") for m in body.get("data", [])] if status == 200 else body
    report("GET /models", status, ids, secs)

    question = "Wie lade ich jemanden per WhatsApp zu einem Bommel ein? Antworte in einem Satz."
    schema = {
        "type": "object",
        "properties": {
            "mode": {"type": "string", "enum": ["FAQ", "EXPLAIN"]},
            "faqId": {"type": ["string", "null"]},
            "articleIds": {"type": "array", "items": {"type": "string"}},
        },
        "required": ["mode", "faqId", "articleIds"],
        "additionalProperties": False,
    }
    tool = {
        "type": "function",
        "function": {
            "name": "answer_faq",
            "description": "Send the stored FAQ answer.",
            "parameters": {"type": "object", "properties": {"id": {"type": "string"}}, "required": ["id"]},
        },
    }

    for model in models:
        print(f"\n=== {model}")
        msgs = [{"role": "user", "content": question}]

        status, body, secs = call(base, key, "/chat/completions", {"model": model, "messages": msgs})
        text = body["choices"][0]["message"]["content"] if status == 200 else body
        usage = body.get("usage") if status == 200 else None
        report("plain chat", status, f"{text!r} usage={usage}", secs)

        status, chunks, secs = call(
            base, key, "/chat/completions", {"model": model, "messages": msgs, "stream": True}, stream=True
        )
        detail = f"{len(chunks)} lines, last: {chunks[-1][:80]}" if status == 200 else chunks
        report("streaming", status, detail, secs)

        router_msgs = [
            {"role": "system", "content": "Du bist ein Router. Antworte nur mit JSON nach Schema. FAQ-Index: f1 = 'Wie lade ich per WhatsApp ein?'. Artikel-Index: a1 = 'Belege und Upload-Links'."},
            {"role": "user", "content": "Wie lade ich jemanden per WhatsApp ein?"},
        ]
        status, body, secs = call(
            base, key, "/chat/completions",
            {
                "model": model,
                "messages": router_msgs,
                "response_format": {"type": "json_schema", "json_schema": {"name": "route", "strict": True, "schema": schema}},
            },
        )
        content = body["choices"][0]["message"]["content"] if status == 200 else body
        valid = False
        if status == 200:
            try:
                parsed = json.loads(content)
                valid = parsed.get("mode") in ("FAQ", "EXPLAIN")
            except ValueError:
                pass
        report("response_format json_schema", status, f"valid={valid} {content!r}", secs)

        status, body, secs = call(
            base, key, "/chat/completions",
            {"model": model, "messages": [{"role": "user", "content": "Beantworte die FAQ f1."}], "tools": [tool]},
        )
        detail = body["choices"][0]["message"].get("tool_calls") if status == 200 else body
        report("tools parameter", status, detail, secs)


if __name__ == "__main__":
    main()
