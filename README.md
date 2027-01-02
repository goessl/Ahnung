<img src="doc/icon.png" alt="" width="120" align="right">

# Ahnung

**Evidence-driven palaeography and knowledge deduction: from the ink on the
paper to a graph of what is known.**

You read your documents and enter what each one states. Ahnung deduces the rest:
it finds the same people, events and places in all of them, joins them into one
graph, and shows where your sources contradict each other. Every value leads
back to the document stating it, down to the ink on the paper.

**[Download](https://github.com/goessl/Ahnung/releases/latest)** ·
[Get started](#get-started) ·
[Bebilderte Anleitung auf Deutsch](doc/USAGE.md) ·
[All windows at a glance](doc/sitemap.png) ·
[Roadmap](#roadmap)

> **Ahnung is still experimental.** It works, but until version 1.0 anything may
> change, and a new version may not open the databases of an older one. Keep the
> version you made a database with for as long as you need it.

![The main window: documents on the left, the graph deduced from them on the right](doc/main.png)

## Why Ahnung?

- **No knowledge without evidence.** You never edit the knowledge itself, only
  what a document states. The graph is deduced from that, anew with every change.
- **Contradictions come to light.** Nothing is overwritten: where documents
  disagree, you see every version, each with its evidence.
- **Rule-based deduction.** Ahnung merges by a few fixed rules and tells why, for
  every box in the graph. You have the last word.
- **For any subject.** Made for genealogy, but you define what there is and how
  it relates: just as well for historical research, forensics or investigations.
- **Free, offline, yours.** One open source file that only needs Java, no
  account required. Optional handwriting transcription sends only a previewed
  image to OpenAI on request and incurs separate API charges.

## Features

### Palaeography: every value has its ink

![A document and what it states: the ink of the forename is red, that of the other values blue](doc/evidence.png)

- **Mark the handwriting** stating a value, pixel by pixel. Click ink to get to
  its value, or a value to see its ink. A word can state several values, like the
  surname of a child and its father. What a document says about itself, like its page
  number, has ink too.
- **Detect ink automatically**: select a word, and its ink is found by brightness
  or colour, even on stained paper.
- **Correct it** like in an image editor, with lasso, wand, pen and eraser, and
  check it for specks and gaps.

- **Transcribe handwriting** with OpenAI. Preview the visible area or a selection
  made in the ink editor, review the result and append it to the evidence note
  or use it for a text field. Configure this under *File › Settings…*.
  [Anleitung auf Deutsch mit Screenshots](doc/OPENAI.md)

![Detecting the ink of a word](doc/ink.png)

### Deduction: one graph from all documents

- **Merges automatically** what agrees and doesn't contradict.
- **Lists conflicts**, e.g. two birth dates of one person.
- **Suggests possible matches**, like Huber and Hueber, and leaves them to you.
- **Merge and separate by hand**, with a note why; you can always take it back.
- **Search and explore**: from every value to its evidence, showing only the
  types you need, in the colours you like.

### From the archive to the report

- **Add images**, or scans of church records straight from
  [Matricula Online](https://data.matricula-online.eu): Ahnung puts them into the
  document of their book, with its name, parish and signature.
- **Collect pages in documents**, like those of a church book, or leave a
  photograph on its own. Drag them into, out of and within documents.
- **Use your own structure** of types and attributes, or one of the two for
  genealogy that come with Ahnung.
- **Show it without risk**: open a database only to look at it, and nothing in it can
  be changed by mistake.
- **Export a complete report** to read in any browser, print or pass on: every
  value with its evidence, all documents, notes, decisions and open questions.

## How it deduces

A baptism record states that Paul Huber was born on 2 January 1820. A marriage
record states that Paul Huber, a weaver, married Theresia Moser in 1845. They
agree on his name and nothing contradicts, so the graph has one Paul Huber, with
his birth, his occupation and his wife: **more than any of the documents says.**

A death record gives him another religion. That contradicts, so it stays apart
until you decide that it's him too. Then both religions are shown in red, each
with its evidence.

Objects of different documents are taken for the same if they have the same
type, agree on at least one text, and nothing contradicts, neither in them nor in
what they refer to. What one of them doesn't state is no contradiction: born in
1820 fits born on 2 January 1820. You define what identifies: agreeing
on what many share, like a religion, says nothing, while two marriages of the
same groom are one, unless their dates or brides differ.

## Get started

1. Install [Java](https://adoptium.net/temurin/releases/) 8 or later if you
   don't have it yet; the default settings will do.
2. For the transcription feature, use the JAR built from this checkout (see
   [Build](#build)). For the upstream version, download `Ahnung-all.jar` and `genealogy.schema` from the
   [latest release](https://github.com/goessl/Ahnung/releases/latest).
3. Double click `Ahnung-all.jar`. If nothing opens, run
   `java -jar Ahnung-all.jar` in a terminal.
4. Choose *Create new…* and enter a name for your database.
5. Import the types to start with: *Edit › Edit schema… › Import…*, choose
   `genealogy.schema`, then *OK*. Or add your own there.
6. Add images with *File › Add images…*, or a scan with *File › Add from
   Matricula Online…*, and enter what they state.

F1 opens the help, which explains everything in detail.

Everything, images too, is stored in one folder, an [HSQLDB](https://hsqldb.org)
database. To back it up, close Ahnung and copy the folder. The files aren't
encrypted: keep sensitive ones on an encrypted drive.

### Look around in the example

The [latest release](https://github.com/goessl/Ahnung/releases/latest) also has
`example.zip`, a database to explore: church books, a letter and a photograph of the
Huber family, all invented. Unzip it, choose *Look at existing…*, and open a file in
the folder `Huber family`. For example:

- Unfold *Taufbuch* on the left and double click *Taufe 1820.jpg*: a baptism, what
  it states, and the ink of every value.
- *Review › Conflicts*: Paul Huber has two religions. Click him: the details below
  the graph tell why he is one person nevertheless.
- *Review › Possible matches*: is the witness Paul Hueber him too? Choose *File › Edit
  this database*, and decide it.
- *Firmung 1832.jpg* is still to be entered: try it yourself.

## Your own structure

A **schema** defines the types of evidence and objects and their attributes. Edit
it in the program, or as text. One for an investigation could start like this:

```
evidence type Photo { Text camera, Text taken }
evidence type Statement { Text witness, Text taken }

type Person { Text name }
type Vehicle { Text plate, Text~ colour, Text~ seats, Person owner }
type Sighting { Date date, Text place, Person person, Vehicle vehicle }
type Date { Text~ year, Text~ month, Text~ day, Text~ hour }
```

Values are `Text` or a reference to an object of a type. A date is an object too:
as exact as the evidence, from only a year to the hour. `~` marks what doesn't
identify: two cars aren't the same because both are red. References only identify if
marked with `=`, like `Person= groom` of a marriage. In the list, evidence is called by
its `name`, or else by its `filename`.

The folder [`schemas`](schemas) has two for genealogy: `genealogy.schema` with
the few types most evidence needs, and `gramps.schema` with more detail, after
the data model of [Gramps](https://gramps-project.org).

## Roadmap

- More kinds of evidence than images, e.g. PDFs
- More partial values, e.g. text patterns (regular expressions) and time spans,
  with overlaps and matches found automatically
- Plugin system
  - Import from and export to other tools
- Localisation
- Splitting Ahnung into applications that can be used separately
  - Document database
    - More ways to organise documents, e.g. several books in a collection
  - Palaeography
    - Image correction
    - Glyph labelling
    - Stroke labelling
  - Transcription
    - Preserving the layout
  - Knowledge deduction

## Build

On Linux, clone [BetterSwing](https://github.com/goessl/BetterSwing) next to
this checkout. With a JDK and Apache Ant installed, run `./build.sh` and
`./start.sh`. The latter also builds the JAR if it is missing. Run
`./build.sh test` in a graphical session to run the test suite. The OpenAI
tests use simulated responses and need no key.

The build places the standalone application, schemas, example database and
[offline German guide](doc/Ahnung-Anleitung.html) in `dist/`.

### NetBeans

1. Clone [BetterSwing](https://github.com/goessl/BetterSwing) into the folder
   beside this one.
2. Open this project in NetBeans and build it; BetterSwing is built with it.
   This creates `dist/Ahnung.jar`, which needs `dist/lib`.
3. For one jar with everything in it, run the Ant target `fatjar`. This
   creates `dist/Ahnung-all.jar`, and `dist/example.zip` with the example.

The example is in the folder [`examples`](examples): editing it there changes its
files, so only look at it, or edit a copy. [`doc/Example.java`](doc/Example.java) creates it, and
[`doc/Sitemap.java`](doc/Sitemap.java) makes the pictures of this page from it; how
to run them is at their top.

| Package            | Content                                              |
| ------------------ | ---------------------------------------------------- |
| `ahnung`           | Main window, search, manual decisions, help          |
| `ahnung.evidence`  | Evidence, the objects it states and their windows    |
| `ahnung.schema`    | Types, their text format and editor                  |
| `ahnung.graph`     | Merging objects into the graph, showing it           |
| `ahnung.ink`       | Image viewer, ink detection and editor               |
| `ahnung.transcription` | Provider settings, preview and OpenAI transcription |
| `ahnung.report`    | Exporting everything to a folder with a web page     |
| `ahnung.db`        | Database, and the window to open or create one       |
| `ahnung.matricula` | Downloading scans from Matricula Online              |

## Origin

Sebastian Gössl made the first sketches: a genealogy program and a first
version of Ahnung, then still named Knowledge. Claude, the AI of
[Anthropic](https://www.anthropic.com), then patched everything together and
wrote the finally working program, on Sebastian Gössl's behalf and
instructions.

The sketches are kept in the folder
[`archive` of version 0.9](https://github.com/goessl/Ahnung/tree/v0.9/archive).

## Licence

[MIT](LICENSE). The libraries have their own licences, see
[THIRD-PARTY-LICENSES.txt](THIRD-PARTY-LICENSES.txt).
