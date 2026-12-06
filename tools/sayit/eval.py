#!/usr/bin/env python3
"""Asks the say-it model a set of sentences on this machine, with the same prompt and grammar the
phone uses, and prints what it answered and how long it took.

    python3 tools/sayit/eval.py /path/to/llama-completion /path/to/model.gguf
"""
import json, subprocess, sys, tempfile, time, pathlib

ROOT = pathlib.Path(__file__).resolve().parents[2]
ASSETS = ROOT / "app/src/main/assets/sayit"
PEOPLE = ["maya", "dad", "sam", "priya"]
NOTES = ["groceries", "gift ideas", "work"]

def system():
    t = (ASSETS / "system.txt").read_text().strip()
    return (t.replace("{{people}}", ", ".join(PEOPLE)).replace("{{notes}}", ", ".join(NOTES))
             .replace("{{first_person}}", PEOPLE[0]).replace("{{first_note}}", NOTES[0]))

def prompt(text):
    return (f"<|im_start|>system\n{system()}<|im_end|>\n"
            f"<|im_start|>user\n{text}<|im_end|>\n"
            f"<|im_start|>assistant\n<think>\n\n</think>\n\n")

CASES = [
    ("get me up at quarter to seven tomorrow", {"do": "alarm"}),
    ("i need to be awake by 5 30 in the morning", {"do": "alarm"}),
    ("nap for twenty minutes", {"do": "timer", "for": "twenty minutes"}),
    ("pasta needs 11 mins", {"do": "timer", "for": "11 mins"}),
    ("remind me the car rego is due in march", {"do": "note"}),
    ("we need more olive oil", {"do": "note", "list": "groceries"}),
    ("mum would love a new teapot", {"do": "note", "list": "gift ideas"}),
    ("take me to the nearest chemist", {"do": "directions"}),
    ("whats the way to central station", {"do": "directions"}),
    ("let dad know dinner is at eight", {"do": "text", "to": "dad"}),
    ("message sam happy birthday mate", {"do": "text", "to": "sam"}),
    ("ask priya if she is free saturday", {"do": "text", "to": "priya"}),
    ("give maya a ring", {"do": "call", "to": "maya"}),
    ("phone dad", {"do": "call", "to": "dad"}),
    ("i cant see anything its pitch black", {"do": "switch", "what": "torch", "on": True}),
    ("kill the wifi", {"do": "switch", "what": "wifi", "on": False}),
    ("im about to board the plane", {"do": "switch", "what": "airplane", "on": True}),
    ("connect my headphones", {"do": "switch", "what": "bluetooth", "on": True}),
    ("im going into a meeting", {"do": "ringer"}),
    ("make the screen as dim as it goes", {"do": "brightness"}),
    ("max brightness", {"do": "brightness", "percent": 100}),
    ("put some tunes on", {"do": "open", "tool": "music"}),
    ("how are my shares doing", {"do": "open", "tool": "markets"}),
    ("split the bill three ways", {"do": "open", "tool": "calculator"}),
    ("who won the cricket", {"do": "none"}),
    ("tell me a joke", {"do": "none"}),
    ("order me a pizza", {"do": "none"}),
    ("set an alarm for ten to eight", {"do": "alarm", "time": "ten to eight"}),
    ("wake me at 6 in the evening", {"do": "alarm", "time": "6 in the evening"}),
    ("roast is done in an hour and a quarter", {"do": "timer"}),
    ("we ran out of dishwasher tablets", {"do": "note", "list": "groceries"}),
    ("text maya that the train is delayed", {"do": "text", "to": "maya"}),
    ("cant hear my phone when it rings", {"do": "ringer", "mode": "ring"}),
    ("i am roaming and its costing a fortune", {"do": "switch", "what": "data", "on": False}),
    ("stopwatch", {"do": "open", "tool": "clock"}),
    ("what is the meaning of life", {"do": "none"}),
]

def main():
    exe, model = sys.argv[1], sys.argv[2]
    grammar = str(ASSETS / "grammar.gbnf")
    right = 0
    for text, want in CASES:
        with tempfile.NamedTemporaryFile("w", suffix=".txt", delete=False) as f:
            f.write(prompt(text)); path = f.name
        t = time.time()
        out = subprocess.run([exe, "-m", model, "-f", path, "--grammar-file", grammar, "-n", "80", "--temp", "0",
                              "-no-cnv", "--no-display-prompt", "--simple-io", "--no-warmup", "-t", "4", "--special"],
                             capture_output=True, text=True, timeout=300).stdout.strip()
        took = time.time() - t
        out = out.split("<|im_end|>")[0].replace("[end of text]", "").strip()
        try: got = json.loads(out)
        except Exception: got = {"bad": out}
        ok = all(got.get(k) == v for k, v in want.items())
        right += ok
        print(f"{'ok  ' if ok else 'MISS'} {took:4.1f}s  {text!r:52} -> {json.dumps(got)}")
    print(f"\n{right}/{len(CASES)} as expected")

if __name__ == "__main__":
    main()
