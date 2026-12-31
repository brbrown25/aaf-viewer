# Check a file before handing it over

The **Check** tab looks for things that are wrong in a file, and for things that often go wrong when it moves to another application or another person.

![The check of the sample project](images/check.png)

There are two results, because they answer different questions. A file can be perfectly valid and still arrive without its media.

- **The file itself:** is the file in order?
- **Handing it over:** what should you, or the person you send it to, look at?

Open a finding to see every place it was found in. Select one of those to see the object on the right, then use **Show on timeline** or **Show in metadata** to go there. **Export report…** saves everything as a web page that you can send, or print from your browser.

!!! warning "No findings is not a promise"
    These checks cannot tell whether a given application will open the file, or whether media outside the file exists. Always test the import before you rely on it.

| Label | What it means |
| --- | --- |
| **Problem** | Something is wrong or missing |
| **Warning** | It may be meant, but it often causes trouble |
| **Note** | Good to know before handing over |

## The file itself

| Check | Label | Why it matters |
| --- | --- | --- |
| Every part of the file can be read | Problem | Damaged parts are missing from everything else the app shows. |
| Every object has a class that the file describes | Warning | An AAF describes its own classes. Another application cannot know what an undescribed object is. |
| Objects have the properties that their class requires | Problem | An application may refuse the file, or leave the object out. |
| Values have the type that the file describes | Problem | The value cannot be understood. |
| References lead to something in the file | Problem | The object uses a definition or a track that is not there. |
| No two mobs have the same identifier | Problem | Clips find their source by its identifier, so they may find the wrong one. |
| Sequences are as long as the parts on them | Warning | Applications may place what follows at different times. |

## Handing it over

| Check | Label | Why it matters |
| --- | --- | --- |
| The sources of clips are described in the file | Problem | Nothing says what the clip is made of, so it will probably be empty. |
| Media is included in the file | Warning | The receiver needs the media files as well. The finding says where each one is expected. |
| All picture has the same frame rate | Warning | Converting between rates can shift cuts or sync. Even 23.976 and 24 differ. |
| All sound has the same sample rate | Warning | Sound at another rate has to be converted, or it plays at the wrong speed. |
| Clips have at least 1 second of spare material on each side | Note | This spare material is called a **handle**. Without it, nobody can extend the clip or add a longer fade. |
| Which effects are used | Note | Effects often do not carry over. The list tells you what to look at after importing. |
| Sequences and master clips have names | Note | Clips without a name cannot be told apart in a list. |
| The main sequence has a timecode track | Warning | It is hard to line up with other versions, or with notes. |
| Clips lead back to a source timecode | Note | Timecode is the usual way to find the material in the original recording. |

Handles are measured against the clip's source as this file describes it. The original recording may be longer. For a clip inside a speed change they are only a rough guide.

## Try it in class

Open the sample project and its check. The file itself has no findings, but the media is not included. Which files would you have to send along? Which clips could the receiver not extend?
