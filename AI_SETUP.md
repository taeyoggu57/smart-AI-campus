# Integrated local AI setup

This project supports Ollama as its local generative AI provider.

1. Install Ollama for Windows.
2. Open CMD and run `ollama pull llama3.2:3b` once.
3. Check `ollama list` and `curl http://localhost:11434/api/tags`.
4. Start the ERP using `run.bat`.
5. Open Campus AI Assistant after logging in.

Default settings:
- URL: `http://127.0.0.1:11434`
- Model: `llama3.2:3b`

Change settings in CMD before launching:
```cmd
set OLLAMA_URL=http://127.0.0.1:11434
set OLLAMA_MODEL=llama3.2:3b
run.bat
```

If Ollama is not available, the built-in ERP-aware assistant responds using the signed-in user's permitted context. The app does not require an API key or send student records to a cloud AI provider.
