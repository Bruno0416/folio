//! Research-only UTF-16 adapter for a persistent UTF-8 rope. Folio never loads this library.
use ropey::Rope;
use std::collections::VecDeque;
use std::ops::Range;

mod bridge;

#[derive(Debug)]
pub enum Error {
    Range,
    ScalarBoundary,
    InvalidHandle,
    InvalidText,
    InvalidOperation,
    Locked,
    Jni,
}
type Result<T> = std::result::Result<T, Error>;

#[derive(Clone)]
struct Revision {
    text: Rope,
    selection: (usize, usize),
    // (kind, start offset, end offset) for the changed block styles.
    styles: Vec<i32>,
}
pub struct Document {
    state: Revision,
    past: VecDeque<Revision>,
    future: Vec<Revision>,
}

fn units(text: &str) -> usize {
    text.encode_utf16().count()
}
fn u16_position(rope: &Rope, char_index: usize) -> usize {
    rope.char_to_utf16_cu(char_index)
}
fn scalar(rope: &Rope, pos: usize) -> Result<usize> {
    if pos > rope.len_utf16_cu() {
        return Err(Error::Range);
    }
    let ch = rope.utf16_cu_to_char(pos);
    if u16_position(rope, ch) == pos {
        Ok(ch)
    } else {
        Err(Error::ScalarBoundary)
    }
}
#[derive(Copy, Clone, PartialEq)]
enum Block {
    Text,
    Task,
    CheckedTask,
    Heading(usize),
    Bullet,
    Quote,
}
fn prefix(line: &str) -> (usize, usize, Block) {
    let no_indent = line.trim_start_matches([' ', '\t']);
    let indent = line.len() - no_indent.len();
    for (marker, block) in [
        ("- [ ] ", Block::Task),
        ("- [x] ", Block::CheckedTask),
        ("- [X] ", Block::CheckedTask),
        ("### ", Block::Heading(3)),
        ("## ", Block::Heading(2)),
        ("# ", Block::Heading(1)),
        ("- ", Block::Bullet),
        ("* ", Block::Bullet),
        ("> ", Block::Quote),
    ] {
        if no_indent.starts_with(marker) {
            return (indent, indent + marker.len(), block);
        }
    }
    (indent, indent, Block::Text)
}

impl Document {
    pub fn new(text: &str) -> Self {
        Self {
            state: Revision {
                text: Rope::from_str(text),
                selection: (0, 0),
                styles: Vec::new(),
            },
            past: VecDeque::new(),
            future: Vec::new(),
        }
    }
    fn utf16_len(&self) -> usize {
        self.state.text.len_utf16_cu()
    }
    pub fn snapshot(&self) -> String {
        self.state.text.to_string()
    }
    pub fn visible(&self, start: usize, end: usize) -> Result<String> {
        let chars = self.chars(start, end)?;
        Ok(self.state.text.slice(chars).to_string())
    }
    fn chars(&self, start: usize, end: usize) -> Result<Range<usize>> {
        if end < start {
            return Err(Error::Range);
        }
        Ok(scalar(&self.state.text, start)?..scalar(&self.state.text, end)?)
    }
    fn line_start(&self, line: usize) -> usize {
        u16_position(&self.state.text, self.state.text.line_to_char(line))
    }
    fn line_at(&self, pos: usize) -> Result<usize> {
        Ok(self.state.text.char_to_line(scalar(&self.state.text, pos)?))
    }
    fn line(&self, num: usize) -> String {
        let line = self.state.text.line(num);
        let len = line.len_chars();
        let end = if len > 0 && line.char(len - 1) == '\n' {
            len - 1
        } else {
            len
        };
        line.slice(..end).to_string()
    }
    fn style_region(&self, first: usize, last: usize) -> Vec<i32> {
        let mut out = Vec::new();
        for index in first..=last {
            let line = self.line(index);
            let start = self.line_start(index);
            let (indent, prefix_end, block) = prefix(&line);
            if block == Block::Text {
                continue;
            }
            let token = if matches!(block, Block::Task | Block::CheckedTask) {
                10
            } else {
                8
            };
            out.extend([token, (start + indent) as i32, (start + prefix_end) as i32]);
            let content = match block {
                Block::Heading(level) => Some(level as i32 - 1),
                Block::Quote => Some(7),
                _ => None,
            };
            if let Some(kind) = content.filter(|_| prefix_end < line.len()) {
                out.extend([
                    kind,
                    (start + prefix_end) as i32,
                    (start + units(&line)) as i32,
                ]);
            }
        }
        out
    }
    pub fn replace(&mut self, start: usize, end: usize, insert: &str) -> Result<()> {
        let range = self.chars(start, end)?;
        let first = self.state.text.char_to_line(range.start);
        let cursor = start.checked_add(units(insert)).ok_or(Error::Range)?;
        if self.utf16_len() - (end - start) + units(insert) > i32::MAX as usize {
            return Err(Error::Range);
        }
        self.past.push_back(self.state.clone());
        if self.past.len() > 64 {
            self.past.pop_front();
        }
        self.future.clear();
        self.state.text.remove(range.clone());
        self.state.text.insert(range.start, insert);
        self.state.selection = (cursor, cursor);
        let last = self.line_at(cursor)?;
        self.state.styles = self.style_region(first, last);
        Ok(())
    }
    pub fn enter(&mut self, pos: usize) -> Result<()> {
        let index = self.line_at(pos)?;
        let start = self.line_start(index);
        let line = self.line(index);
        let (indent, body, block) = prefix(&line);
        let continuation = match block {
            Block::Task | Block::CheckedTask => "- [ ] ",
            Block::Quote => "> ",
            Block::Bullet => &line[indent..body],
            _ => "",
        };
        if continuation.is_empty() || pos < start + body {
            return self.replace(pos, pos, "\n");
        }
        if line[body..].trim().is_empty() {
            return self.replace(start, start + units(&line), "");
        }
        self.replace(pos, pos, &format!("\n{}{continuation}", &line[..indent]))
    }
    pub fn toggle(&mut self, pos: usize) -> Result<()> {
        let index = self.line_at(pos)?;
        let start = self.line_start(index);
        let line = self.line(index);
        let (_, body, block) = prefix(&line);
        let marker = match block {
            Block::Task => "x",
            Block::CheckedTask => " ",
            _ => return Err(Error::InvalidOperation),
        };
        self.replace(start + body - 3, start + body - 2, marker)?;
        self.state.selection = (start + units(&line), start + units(&line));
        Ok(())
    }
    pub fn checklist(&mut self, anchor: usize, focus: usize) -> Result<()> {
        let lo = anchor.min(focus);
        let hi = anchor.max(focus);
        let chars = self.chars(lo, hi)?;
        let first = self.state.text.char_to_line(chars.start);
        let last = self
            .state
            .text
            .char_to_line(if lo == hi { chars.end } else { chars.end - 1 });
        let start = self.line_start(first);
        let mut patches = Vec::new();
        let mut finish = start;
        for idx in first..=last {
            let line = self.line(idx);
            let off = self.line_start(idx);
            finish = off + units(&line);
            if lo != hi && line.trim().is_empty() {
                continue;
            }
            let (indent, end, kind) = prefix(&line);
            patches.push((off + indent, off + end, kind));
        }
        let remove = patches
            .iter()
            .all(|(_, _, k)| matches!(k, Block::Task | Block::CheckedTask));
        let mut text = String::new();
        let mut prev = start;
        let mut delta = 0isize;
        let mut selection = [anchor, focus];
        for (s, e, k) in patches {
            text.push_str(&self.visible(prev, s)?);
            let existing;
            let new = if remove {
                ""
            } else {
                match k {
                    Block::CheckedTask | Block::Task => {
                        existing = self.visible(s, e)?;
                        &existing
                    }
                    _ => "- [ ] ",
                }
            };
            text.push_str(new);
            let adjustment = new.len() as isize - (e - s) as isize;
            for (value, original) in selection.iter_mut().zip([anchor, focus]) {
                if original >= e {
                    *value = value.checked_add_signed(adjustment).ok_or(Error::Range)?;
                } else if original >= s {
                    *value = s.checked_add_signed(delta).ok_or(Error::Range)? + new.len();
                }
            }
            delta += adjustment;
            prev = e;
        }
        text.push_str(&self.visible(prev, finish)?);
        self.replace(start, finish, &text)?;
        self.state.selection = (selection[0], selection[1]);
        Ok(())
    }
    pub fn undo(&mut self) -> Result<()> {
        let previous = self.past.pop_back().ok_or(Error::InvalidOperation)?;
        self.future
            .push(std::mem::replace(&mut self.state, previous));
        Ok(())
    }
    pub fn redo(&mut self) -> Result<()> {
        let next = self.future.pop().ok_or(Error::InvalidOperation)?;
        self.past
            .push_back(std::mem::replace(&mut self.state, next));
        Ok(())
    }
}

pub(crate) fn apply(doc: &mut Document, op: i32, a: usize, b: usize, text: &str) -> Result<usize> {
    match op {
        1 => doc.replace(a, b, text)?,
        2 => doc.enter(a)?,
        3 => doc.toggle(a)?,
        4 => doc.checklist(a, b)?,
        5 => doc.undo()?,
        6 => doc.redo()?,
        _ => return Err(Error::InvalidOperation),
    }
    Ok(doc.state.selection.1)
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn edits_preserve_unicode_and_direction() {
        let mut d = Document::new("- [x] é🌻\n> café\n");
        assert!(matches!(d.replace(8, 8, "x"), Err(Error::ScalarBoundary)));
        d.checklist(16, 0).unwrap();
        assert_eq!(d.snapshot(), "- [x] é🌻\n- [ ] café\n");
        assert!(d.state.selection.0 > d.state.selection.1);
        d.undo().unwrap();
        assert_eq!(d.snapshot(), "- [x] é🌻\n> café\n");
        d.redo().unwrap();
        d.enter(7).unwrap();
        assert!(d.snapshot().contains("é\n- [ ] 🌻"));
    }
    #[test]
    fn empty_task_and_trailing_line_are_separate() {
        let mut d = Document::new("  - [ ] \nTitle");
        d.enter(8).unwrap();
        assert_eq!(d.snapshot(), "\nTitle");
        d.checklist(1, 6).unwrap();
        assert_eq!(d.snapshot(), "\n- [ ] Title");
        assert!(d.visible(1, 100).is_err());
        assert!(d.visible(3, 1).is_err());
    }
}
