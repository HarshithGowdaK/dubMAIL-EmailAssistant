# ✉ AI Email Priority Assistant

A fully local, Java-only AI-powered email assistant that fetches, parses, and
intelligently ranks your emails by priority.

## Features

- **Smart prioritisation** — multi-signal scoring engine (0–100)
- **Category classification** — work / finance / legal / personal / newsletter / spam
- **Action detection** — flags emails requiring your response
- **Reply suggestions** — template-based drafts for action-required emails
- **Learning system** — adapts to sender engagement over time
- **VIP & blocklist** — manually boost or suppress senders
- **IMAP support** — connects to any standard IMAP server (Gmail, Outlook, etc.)
- **Demo mode** — works offline with realistic sample data
- **Profile persistence** — preferences saved to `~/.email-assistant/profile.json`

---

## Requirements

| Requirement | Version |
|-------------|---------|
| Java JDK    | 21+     |
| Maven       | 3.9+    |

---

## Quick Start (3 steps)

```bash
# 1 — Clone / unzip the project
cd email-assistant

# 2 — Build the fat JAR
mvn clean package -q

# 3 — Run
java --enable-preview -jar target/email-assistant-1.0.0.jar
```

Then in the terminal:
```
> demo          # load 12 sample emails and rank them
> read 1        # read the highest-priority email
> stats         # view inbox summary
```

---

## IMAP Configuration (optional)

To connect to a real mailbox, edit `~/.email-assistant/profile.json` after
the first run:

```json
{
  "imapHost": "imap.gmail.com",
  "imapPort": 993,
  "imapUsername": "you@gmail.com",
  "useSSL": true,
  "maxFetchCount": 50
}
```

> **Gmail users**: Create an **App Password** in Google Account → Security →
> App Passwords. Use that password, not your main Google password.

Then run:
```
> fetch
Enter IMAP password: ••••••••••••
```

---

## CLI Commands

| Command         | Description |
|----------------|-------------|
| `demo`          | Load 12 sample emails |
| `fetch`         | Connect to IMAP and download unread emails |
| `read <#>`      | Open email by row number |
| `reply <#>`     | Show suggested reply |
| `vip <email>`   | Mark sender as VIP (+35 score boost always) |
| `block <email>` | Block sender (-80 score always) |
| `filter <cat>`  | Filter by category: work/finance/legal/personal/newsletter/spam |
| `stats`         | Show inbox statistics |
| `quit`          | Save profile and exit |

---

## How Prioritisation Works

Each email is run through a multi-signal pipeline. Every signal contributes
a signed integer score; the final score is clamped to [0, 100].

```
Signal                           Max contribution   Direction
─────────────────────────────    ──────────────    ─────────
Urgency keywords (subject)            +25          positive
Urgency keywords (body)               +15          positive
Action-required phrases               +20          positive
VIP sender                            +35          positive
VIP domain                            +20          positive
High-trust domain (gov/edu/mil)       +10          positive
Engagement learning                   +15          positive
Recency (< 1 h old)                   +10          positive
Recency (> 72 h old)                  -10          negative
Has attachment                        + 5          positive
Category modifier                    ±30           bidirectional
Spam/newsletter signals               -60          negative
User-defined keywords              ±user-set       bidirectional
Blocked sender                        -80          negative
```

Priority levels:
- **CRITICAL** (90–100) — immediate attention required
- **HIGH**     (70–89)  — important, handle today
- **MEDIUM**   (40–69)  — worth reading soon
- **LOW**      (0–39)   — low urgency / informational

---

## Architecture

```
EmailAssistantApp (entry point)
│
├── CliInterface          — interactive terminal UI
│
├── EmailFetcher          — IMAP connector + mock data factory
│   └── MockEmailFactory  — 12 realistic demo emails
│
├── EmailParser           — MIME → Email domain object
│
├── PriorityEngine        — multi-signal scoring pipeline
│   ├── CategoryClassifier  — rule-based email categorisation
│   └── ReplyEngine         — template reply drafter
│
├── model/
│   ├── Email             — central data object
│   └── UserProfile       — persisted preferences + learning data
│
└── util/
    └── ProfileStore      — JSON load/save for UserProfile
```

---

## Running Tests

```bash
mvn test
```

9 unit tests covering:
- Urgency keyword scoring
- VIP and blocked sender effects
- Newsletter/spam detection
- Recency signals
- Category classification
- User keyword learning

---

## Future Improvements

1. **Local LLM integration** — call Ollama's HTTP API (`http://localhost:11434`)
   to replace templates with generative reply drafts and better category classification.

2. **JavaFX GUI** — replace the CLI with a visual inbox dashboard using
   `javafx.scene.control.TableView` for the ranked list.

3. **Lucene indexing** — use Apache Lucene to full-text index and search
   the local email archive for pattern-learning queries.

4. **Thread-aware scoring** — detect email threads and boost score of
   emails in active conversations.

5. **Calendar integration** — cross-reference email deadlines with
   Google/iCal calendar to adjust urgency dynamically.

6. **Attachment analysis** — parse PDF/DOCX attachments for keywords
   like "sign", "approve", "NDA" to improve action detection.

7. **On-device TF-IDF classifier** — train a lightweight TF-IDF model
   on the user's own email history for personalised categorisation.
# dubMAIL-EmailAssistant
# dubMAIL-EmailAssistant
