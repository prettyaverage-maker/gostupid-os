---
sketch: 003
name: conversation-in-place
question: "How is a conversation across apps read and answered from the stream?"
winner: "B"
tags: [inbox, messages, reply]
---

# Sketch 003: Conversation in place

## Design Question
Messages from any app land in the stream with a mark for where they came from. When you tap one, or want
to write to someone, where does the conversation go and where do you type?

## How to View
open .planning/sketches/003-conversation-in-place/index.html

## Variants
- **A: Opens in the stream** — the conversation unfolds where the message was, the rest of the stream
  stays around it, and a reply field appears under it.
- **B: Takes the screen** — the conversation takes everything above the keys, the person's name moves
  into the top line, and you go back with the gesture.
- **C: The line is the reply** — no reply field. Tapping someone puts their name on the say-it line and
  what you type after it is the message.

## What to Look For
- Maya writes by SMS and by WhatsApp: is one conversation per person, with a mark on each message, right?
- Sam's message is old enough that its notification has gone: other apps can then only be opened, not
  answered from here. Is that acceptable?
- Where your eyes are when you type: on the conversation, or up at the top line?

## Result (2026-12-08)
**B: Takes the screen.** A conversation takes everything above the keys and the person's name moves into the top line; the gesture goes back to the stream. One conversation per person, with a mark on each message for the service it came through. A message from another app whose notification has gone can only open that app.
