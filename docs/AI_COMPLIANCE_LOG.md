# Appendix 2(b): AI Compliance & Prompt Activity Log (SafeSip UM)

## Overview
This document records the mandatory AI tool usage history, prompt summaries, raw outputs, and human verification/edits across the development team, along with an AI Accuracy Evaluation for the `MaintenanceNLPEngine`.

---

## 1. AI Tool Usage & Prompt Activity Log

| Date | Member / Module | AI Tool / LLM | Prompt Summary | Raw Output Summary | Human Verification / Edits |
| :--- | :--- | :--- | :--- | :--- | :--- |
| *YYYY-MM-DD* | *Member 2 / Backend* | *Gemini / ChatGPT* | *[Placeholder: e.g., Firestore security rules for station transactions]* | *[Placeholder: Rule draft structure]* | *[Placeholder: Reviewed transaction constraints, verified rule simulation tests]* |
| *YYYY-MM-DD* | *Member 3 / Map* | *Gemini / ChatGPT* | *[Placeholder: e.g., Google Maps camera bounds & marker recycling]* | *[Placeholder: Code snippet for MarkerOptions & LatLngBounds]* | *[Placeholder: Tested on emulator, optimized sync loop]* |
| *YYYY-MM-DD* | *Member 4 / Reports* | *Gemini / ChatGPT* | *[Placeholder: e.g., FileProvider setup for secure camera photo attachments]* | *[Placeholder: XML file_paths.xml & intent chooser code]* | *[Placeholder: Verified URI permission grants and ownership checks]* |
| *YYYY-MM-DD* | *Member 5 / AI Triage* | *Gemini / ChatGPT* | *[Placeholder: e.g., NLP engine scoring algorithm & 3-report operation cap]* | *[Placeholder: Scoring helper class & priority sorter]* | *[Placeholder: Verified test cases in MaintenanceNLPEngineTest]* |
| *YYYY-MM-DD* | *Member 6 / QA* | *Gemini / ChatGPT* | *[Placeholder: e.g., Performance documentation NFR targets]* | *[Placeholder: Markdown structure for PERFORMANCE_TESTING.md]* | *[Placeholder: Outlined Firebase emulator load testing targets]* |

---

## 2. AI Accuracy Evaluation (`MaintenanceNLPEngine`)

To validate that `MaintenanceNLPEngine` correctly classifies and prioritizes campus feedback without hallucination or failure, test cases are evaluated against structured inputs:

| Sample Input (Feedback & Rating) | Expected Category & Priority | NLP Engine Output | Match (Y/N) | Notes / Observations |
| :--- | :--- | :--- | :--- | :--- |
| *Review: "Water is boiling hot and dead", 1★, Category: Broken Cooler* | *Broken Cooler / HIGH* | *Category: Broken Cooler, Score: 14+, Severity: HIGH* | *[Yes/No]* | *Structured category weight (6) + star rating weight (8) correctly triggers HIGH priority.* |
| *Review: "Strange metallic rust taste", 2★, Category: Dirty Filter* | *Dirty Filter / HIGH* | *Category: Dirty Filter, Score: 13, Severity: HIGH* | *[Yes/No]* | *Keyword boost ("rust", "taste") + rating (6) successfully identified.* |
| *Review: "Water trickling very slowly", 3★, Category: Low Pressure* | *Low Pressure / MEDIUM* | *Category: Low Pressure, Score: 7, Severity: MEDIUM* | *[Yes/No]* | *Maps to LOW PRESSURE status and MEDIUM priority.* |
| *Review: "Tap dripping slightly", 4★, Category: Leaking Tap* | *Leaking Tap / LOW* | *Category: Leaking Tap, Score: 4, Severity: LOW* | *[Yes/No]* | *Low severity input correctly categorized as LOW priority.* |
