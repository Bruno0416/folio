use super::{apply, Document, Error, Result};
use jni::objects::{JCharArray, JClass};
use jni::sys::{jcharArray, jint, jintArray, jlong, jlongArray};
use jni::JNIEnv;
use std::collections::HashMap;
use std::hint::black_box;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::sync::atomic::{AtomicI64, Ordering};
use std::sync::{Mutex, OnceLock};
use std::time::Instant;

static DOCS: OnceLock<Mutex<HashMap<i64, Document>>> = OnceLock::new();
static SERIAL: AtomicI64 = AtomicI64::new(1);
fn registry() -> &'static Mutex<HashMap<i64, Document>> {
    DOCS.get_or_init(Default::default)
}
fn doc<T>(id: i64, work: impl FnOnce(&mut Document) -> Result<T>) -> Result<T> {
    let mut docs = registry().lock().map_err(|_| Error::Locked)?;
    work(docs.get_mut(&id).ok_or(Error::InvalidHandle)?)
}
fn read(env: &JNIEnv, array: &JCharArray) -> Result<String> {
    let len = env.get_array_length(array).map_err(|_| Error::Jni)? as usize;
    let mut units = vec![0u16; len];
    env.get_char_array_region(array, 0, &mut units)
        .map_err(|_| Error::Jni)?;
    String::from_utf16(&units).map_err(|_| Error::InvalidText)
}
// The JVM owns the input references for the call. All array access uses checked JNI wrappers.
// The callback returns only primitives and local references. A Rust unwind ends here.
fn boundary<'a, T: Default>(
    mut env: JNIEnv<'a>,
    f: impl FnOnce(&mut JNIEnv<'a>) -> Result<T>,
) -> T {
    let outcome = catch_unwind(AssertUnwindSafe(|| f(&mut env)));
    match outcome {
        Ok(Ok(value)) => value,
        other => {
            let message = match other {
                Ok(Err(e)) => format!("{e:?}"),
                _ => "Native panic".to_owned(),
            };
            if !env.exception_check().unwrap_or(true) {
                let _ = env.throw_new("java/lang/IllegalStateException", message);
            }
            T::default()
        }
    }
}
#[no_mangle]
pub extern "system" fn Java_Native_open(env: JNIEnv, _class: JClass, src: JCharArray) -> jlong {
    boundary(env, |env| {
        let text = read(env, &src)?;
        let id = SERIAL
            .fetch_update(Ordering::Relaxed, Ordering::Relaxed, |v| v.checked_add(1))
            .map_err(|_| Error::Range)?;
        registry()
            .lock()
            .map_err(|_| Error::Locked)?
            .insert(id, Document::new(&text));
        Ok(id)
    })
}
#[no_mangle]
pub extern "system" fn Java_Native_close(env: JNIEnv, _class: JClass, id: jlong) {
    boundary(env, |_| {
        registry()
            .lock()
            .map_err(|_| Error::Locked)?
            .remove(&id)
            .ok_or(Error::InvalidHandle)?;
        Ok(())
    });
}
fn pos(value: i32) -> Result<usize> {
    value.try_into().map_err(|_| Error::Range)
}
#[no_mangle]
pub extern "system" fn Java_Native_edit(
    env: JNIEnv,
    _class: JClass,
    id: jlong,
    op: jint,
    a: jint,
    b: jint,
    input: JCharArray,
) -> jint {
    boundary(env, |env| {
        let fragment = read(env, &input)?;
        doc(
            id,
            |d| Ok(apply(d, op, pos(a)?, pos(b)?, &fragment)? as i32),
        )
    })
}
#[no_mangle]
pub extern "system" fn Java_Native_text(
    env: JNIEnv,
    _class: JClass,
    id: jlong,
    a: jint,
    b: jint,
) -> jcharArray {
    boundary(env, |env| {
        let data = doc(id, |d| {
            if a == -1 && b == -1 {
                Ok(d.snapshot())
            } else {
                d.visible(pos(a)?, pos(b)?)
            }
        })?;
        let units: Vec<_> = data.encode_utf16().collect();
        let result = env
            .new_char_array(units.len() as i32)
            .map_err(|_| Error::Jni)?;
        env.set_char_array_region(&result, 0, &units)
            .map_err(|_| Error::Jni)?;
        Ok(result.into_raw())
    })
}
#[no_mangle]
pub extern "system" fn Java_Native_info(
    env: JNIEnv,
    _class: JClass,
    id: jlong,
    mode: jint,
    a: jint,
    b: jint,
) -> jintArray {
    boundary(env, |env| {
        let values = doc(id, |d| match mode {
            0 => Ok(vec![d.state.selection.0 as i32, d.state.selection.1 as i32]),
            1 => Ok(d.state.styles.clone()),
            2 => Ok(d.style_region(d.line_at(pos(a)?)?, d.line_at(pos(b)?)?)),
            _ => Err(Error::InvalidOperation),
        })?;
        let result = env
            .new_int_array(values.len() as i32)
            .map_err(|_| Error::Jni)?;
        env.set_int_array_region(&result, 0, &values)
            .map_err(|_| Error::Jni)?;
        Ok(result.into_raw())
    })
}
// Called once per batch. Each sample times the safe Rust engine, outside registry locks and JNI.
#[no_mangle]
pub extern "system" fn Java_Native_pure(
    env: JNIEnv,
    _class: JClass,
    id: jlong,
    op: jint,
    a: jint,
    b: jint,
    input: JCharArray,
    repeat: jint,
    samples: jint,
) -> jlongArray {
    boundary(env, |env| {
        let text = read(env, &input)?;
        let a = pos(a)?;
        let b = pos(b)?;
        let repeat = pos(repeat)?;
        let samples = pos(samples)?;
        if samples > 4096 || repeat > 64 || repeat == 0 {
            return Err(Error::Range);
        }
        let times = doc(id, |d| {
            let mut times = Vec::with_capacity(samples);
            for _ in 0..samples {
                let start = Instant::now();
                match op {
                    7 => {
                        black_box(d.visible(a, b)?);
                    }
                    8 => {
                        black_box(d.snapshot());
                    }
                    9 => {
                        black_box(d.style_region(d.line_at(a)?, d.line_at(b)?));
                    }
                    _ => {
                        for i in 0..repeat {
                            black_box(apply(d, op, a + i, b + i, &text)?);
                        }
                    }
                }
                times.push(start.elapsed().as_nanos() as i64);
                if op < 7 {
                    for _ in 0..repeat {
                        d.undo()?
                    }
                }
            }
            Ok(times)
        })?;
        let result = env
            .new_long_array(times.len() as i32)
            .map_err(|_| Error::Jni)?;
        env.set_long_array_region(&result, 0, &times)
            .map_err(|_| Error::Jni)?;
        Ok(result.into_raw())
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::{Arc, Barrier};
    use std::thread;

    #[test]
    fn concurrent_edits_serialize_and_closed_handle_is_rejected() {
        let id = -7;
        registry().lock().unwrap().insert(id, Document::new(""));
        let gate = Arc::new(Barrier::new(3));
        let mut workers = Vec::new();
        for symbol in ["a", "b"] {
            let gate = gate.clone();
            workers.push(thread::spawn(move || {
                gate.wait();
                for _ in 0..100 {
                    doc(id, |d| d.replace(0, 0, symbol)).unwrap();
                }
            }));
        }
        gate.wait();
        for worker in workers {
            worker.join().unwrap();
        }
        let text = doc(id, |d| Ok(d.snapshot())).unwrap();
        assert_eq!(text.bytes().filter(|c| *c == b'a').count(), 100);
        assert_eq!(text.bytes().filter(|c| *c == b'b').count(), 100);
        registry().lock().unwrap().remove(&id);
        assert!(matches!(
            doc(id, |d| Ok(d.snapshot())),
            Err(Error::InvalidHandle)
        ));
    }
}
