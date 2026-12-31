# For teachers

The app comes with three short lessons, and you can write your own in any text editor. Lessons need no internet connection and no editing application.

![A lesson below the timeline of the sample project](images/lesson.png)

## The lessons in the app

Students start a lesson with **Start a lesson** on the first screen, or from **Help > Lessons**. The app then opens the sample project.

| Lesson | What students find out |
| --- | --- |
| **Find the recording behind a clip** | How a clip leads to a master clip, a media file and the file it was imported from |
| **The edit and the media** | What the sequence holds, what the file says about the media, and why they are kept apart |
| **Would this arrive complete?** | What would be missing if they sent the sample project as it is |

Each step says what to do and notices when it is done. **Hint** helps, **Skip** goes on without doing the step, and **Back** returns to an earlier one. Steps can be done with the mouse or the keyboard.

The app does not save or send answers. To see how students did, ask them to show you the last step, which says how many steps they did.

!!! note "Screen readers"
    A new step, a finished step and a wrong answer each move the keyboard focus to the lesson, so that a screen reader reads them out. The blocks on the timeline are drawn as one picture, so a student who uses a screen reader may prefer the list on the left and the **Metadata** and **Check** tabs. We have not yet tested the lessons with a real screen reader, so please try one before you rely on it.

## Write your own lesson

A lesson is a plain text file with a name and a value on each line. Save it with UTF-8 encoding and a name that ends in `.txt`. Students open it with **Help > Lessons > Open Lesson File…**

This is a complete lesson:

```properties
# Lines that start with # are notes to yourself.
title=Meet the sound tracks
goal=Find out what is on the sound tracks of the sample project.
file=sample

step.1=Open one of the purple effects on the sound tracks with the arrow at its start.
step.1.hint=The effects are called Audio Pan.
step.1.done=open: Audio Pan
step.1.then=Below the effect are the sound clips that it works on.

step.2=Now click the effect itself.
step.2.hint=It fills a whole sound track. Click near its top edge, because a click on the dashed line selects the panning.
step.2.done=select: OperationGroup, Audio Pan
step.2.then=AAF calls an effect with its material an operation group.

step.3=What does panning change?
step.3.choices=How loud the sound is | Where the sound comes from | How long the sound is
step.3.done=answer: Where the sound comes from
step.3.then=It places the sound between the left and the right speaker.

step.4=Tell the person next to you what else you would expect on a sound track.
```

### At the top

| Name | What it is |
| --- | --- |
| `title` | The name of the lesson |
| `goal` | What the student will find out |
| `file` | Write `sample` to open the sample project. Leave the line out for a lesson about another file, and ask the student to open that file in step 1. |

### In a step

Number the steps from 1, without gaps.

| Name | What it is |
| --- | --- |
| `step.1` | What to do, or a question |
| `step.1.hint` | Shown when the student asks for a hint. Optional. |
| `step.1.done` | What finishes the step, from the table below. Leave it out for a step that is only to read or talk about. |
| `step.1.then` | A short explanation, shown once the step is done. Optional. |
| `step.1.choices` | The answers to a question, with `|` between them |

### What can finish a step

| Write | The step is done when |
| --- | --- |
| `tab: Check` | That tab is in front: `Timeline`, `Connections`, `Metadata`, `Class model` or `Check` |
| `select: SourceClip` | An object of that class is selected, anywhere in the app |
| `select: Master clip, KOLL-HD.mp4` | An object with that name is selected. `Sequence`, `Master clip`, `Media file`, `Imported from`, `Tape` and `Film` work as well as class names. |
| `open: A1` | A block, a track or a group of tracks with that name is open on the timeline |
| `finding: Effects are used` | That finding, or a place in it, is selected in the **Check** tab |
| `answer: Three` | The student picks that answer from the choices |

Capital letters make no difference, except in an answer, which has to match its choice exactly. The panel on the right shows an object's name and class when you select it.

A step is also done if its condition is already true when the student gets there. Picture and sound tracks start open, for example, so `open: A1` is done straight away. Ask for something that starts closed instead, such as a block or the group `Timecode`.

### Good to know

- To split a long line, end it with a backslash (`\`) and continue on the next. Write `\\` for a backslash in the text.
- If something is wrong in the file, the app says what it is and on which line where it can.
- A lesson can only show text and look at what is selected or open. It cannot run anything, so opening one from someone else is safe.
- The format is Java's "properties" format. We chose it because it is easy to type, and the app can read it without another library.
- Use your own project with permission, since students get the file itself, with its names and paths.
