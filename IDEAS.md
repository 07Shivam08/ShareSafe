# Version 2 ideas (not in v1, see PRD section 13)

- Notice new screenshots automatically and offer "Contains a card number. Redact before sharing?"
  (needs photo access; think carefully about privacy and Android 14+ partial photo access).
- PDF redaction (payslips, bank statements).
- More region packs (UK NI number, Canadian SIN, Brazilian CPF, all with checksums).
- On-device LLM label understanding (PRD FR6): Gemini Nano / small Gemma, only when
  `PerformanceBudget.llmAllowed` (HIGH tier) and the model is available; only ADDS masks.
- A Quick Settings tile: "Redact last screenshot".
- Devanagari OCR model for Hindi screenshots (adds a few MB; make it a download, not bundled).
- Baseline profile module (macrobenchmark) generated on a real low-end phone for faster cold start.
