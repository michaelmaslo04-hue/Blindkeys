# BlindKeys

A Fleksy-style Android keyboard for blind users. Tap where you think each letter is,
then swipe right. The decoder guesses the word from where your taps landed plus how
common each word is.

## Gestures
- Tap: add a letter (you feel a click, nothing is spoken)
- Swipe right: type the best word plus a space, and speak it
- Swipe left: remove the last tap, or delete the previous word
- Swipe down / up: next / previous suggestion for the word just typed
- Bottom strip: next keyboard | space | enter

With TalkBack on, swipe slowly. Fast flicks get picked up as TalkBack gestures.

## Installing from your phone
Every push to `main` builds the app on GitHub. When it finishes, open the repository's
**Releases** page and download `app-debug.apk`. Then turn it on in Settings > System >
Keyboard > On-screen keyboard.

## Build on a computer (Android Studio)
1. Run `python3 tools/make_words.py app/src/main/assets/words.txt` (needs the hunspell
   en_US dictionary) to create the word list.
2. Open the folder in Android Studio and let it sync.
3. Run > Edit Configurations > Launch: **Nothing** (there is no app screen, only the keyboard).

## Word list
`app/src/main/assets/words.txt` is generated, not stored in the repo. The hand-ordered words
in `wordlist/` come first, then dictionary words ranked by how common they are, then the
rest of the dictionary (about 110,000 words). Typing "dont" gives "don't".

## Tuning
In `Decoder.kt`:
- `sigma`: how far taps can drift from a key (in key widths). Raise it if typing feels too strict.
- `lmWeight`: how much common words win over tap accuracy.
