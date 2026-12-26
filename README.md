# Ahnung

Finds out what many documents say together. You collect **evidence**, e.g.
scans of church records, and write down what each one states. Ahnung merges
it into one **graph** of what is known, and always shows which evidence says
so. Made for genealogy, but what evidence and objects there are is up to you.

![The main window: evidence on the left, the graph of what it states on the right](doc/main.png)

For example, a baptism record states that Paul Huber was born on 2 January
1820, and a marriage record that Paul Huber, a weaver, married Theresia Moser
in 1845. Both agree on his name and nothing contradicts, so the graph has one
Paul Huber, with his birth, his occupation and his wife. A death record giving
him another religion contradicts: it stays apart until you decide that it's him
too, and then both religions are shown in red, each with its evidence.

## How it works

1. **Add evidence**: images from your computer, or scans downloaded from
   [Matricula Online](https://data.matricula-online.eu) by their page's
   address. Each has a type and attributes saying what it is, e.g. a church
   record with parish and page.
2. **Describe it**: enter the objects it states beside the image, e.g. persons,
   events and places, with their attributes and how they refer to each other. A
   small graph shows what this evidence says on its own.
3. **Mark the ink** if you like: the handwriting stating a value can be marked
   on the image, pixel by pixel. It is detected in the part of the image you
   select, and there are tools to correct it by hand.
4. **Look at the graph**: objects of different evidence are merged
   automatically if they have the same type, agree on a text or date, and
   nothing contradicts.
5. **Review it**: contradictions are listed. Correct the evidence, or merge and
   separate objects by hand; these decisions are kept and can be taken back.

The **schema** defines the types of evidence and objects and their attributes.
It can be edited in the program at any time, and imported from a file. The
folder [`schemas`](schemas) has two to start with: `Genealogy.schema` with the
few types most evidence needs, and `Gramps.schema` with more detail, after the
data model of [Gramps](https://gramps-project.org).

Everything, images too, is stored in one [HSQLDB](https://hsqldb.org) database,
in files on your computer or on a server.
[All windows at a glance](doc/sitemap.png)

## Run

1. Install [Java](https://adoptium.net/temurin/releases/) 8 or later if you
   don't have it yet; the default settings will do.
2. Download `Ahnung-all.jar` and `Genealogy.schema` from the
   [latest release](https://github.com/goessl/Ahnung/releases/latest). There
   is nothing to install.
3. Double click `Ahnung-all.jar`. If nothing opens, run
   `java -jar Ahnung-all.jar` in a terminal.

Then, to start:

1. Choose *Create new* and a file for the database. It consists of several files
   of that name; to back it up, close Ahnung and copy all of them.
2. Import the types to start with: *Ahnung › Edit schema… › Import…*, choose
   `Genealogy.schema`, then *OK*.
3. Add images with *＋*, or a scan with *File › Add from Matricula Online…*

F1 opens the help, which explains everything in detail.

## Build

1. Clone [BetterSwing](https://github.com/goessl/BetterSwing) into the folder
   beside this one.
2. Open this project in NetBeans and build it; BetterSwing is built with it.
   This creates `dist/Ahnung.jar`, which needs `dist/lib`.
3. For one jar with everything in it, run the Ant target `fatjar`. This
   creates `dist/Ahnung-all.jar`.

| Package            | Content                                              |
| ------------------ | ---------------------------------------------------- |
| `ahnung`           | Main window, search, manual decisions, help          |
| `ahnung.evidence`  | Evidence, the objects it states and their dialogs    |
| `ahnung.schema`    | Types, their text format and editor                  |
| `ahnung.graph`     | Merging objects into the graph, showing it           |
| `ahnung.ink`       | Image viewer, ink detection and editor               |
| `ahnung.db`        | Database, and the dialog to choose one               |
| `ahnung.matricula` | Downloading scans from Matricula Online              |

## Origin

Sebastian Gössl made the first sketches: a genealogy program and a first
version of Ahnung, then still named Knowledge. Claude, the AI of
[Anthropic](https://www.anthropic.com), then patched everything together and
wrote the finally working program, on Sebastian Gössl's behalf and
instructions.

The sketches are kept in the folder
[`archive` of version 0.9](https://github.com/goessl/Ahnung/tree/v0.9/archive).

## License

[MIT](LICENSE). The libraries have their own licenses, see
[THIRD-PARTY-LICENSES.txt](THIRD-PARTY-LICENSES.txt).
