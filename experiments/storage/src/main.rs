use rusqlite::{types::ValueRef, Connection, Result};
use std::{env, fs, hint::black_box, path::Path, time::Instant};

fn config(db: &Connection) -> Result<()> {
    db.execute_batch("PRAGMA page_size=4096; PRAGMA journal_mode=WAL; PRAGMA synchronous=FULL; PRAGMA cache_size=-4096; PRAGMA wal_autocheckpoint=100; PRAGMA foreign_keys=ON")
}

fn scalar(db: &Connection, sql: &str) -> Result<String> {
    db.query_row(sql, [], |row| match row.get_ref(0)? {
        ValueRef::Integer(n) => Ok(n.to_string()),
        ValueRef::Text(t) => Ok(String::from_utf8_lossy(t).into_owned()),
        _ => unreachable!("Expected a scalar PRAGMA"),
    })
}

fn clock(op: &str, iteration: i32, digest: i64, start: Instant) {
    println!(
        "S\t{op}\t{iteration}\t{}\t{digest}",
        start.elapsed().as_nanos()
    );
}

fn resource_counters() -> Result<(u64, String), std::io::Error> {
    let stat = fs::read_to_string("/proc/self/stat")?;
    let fields: Vec<_> = stat
        .rsplit_once(") ")
        .expect("proc stat format")
        .1
        .split_whitespace()
        .collect();
    let ticks = fields[11].parse::<u64>().unwrap() + fields[12].parse::<u64>().unwrap();
    let status = fs::read_to_string("/proc/self/status")?;
    let peak = status
        .lines()
        .find(|line| line.starts_with("VmHWM:"))
        .unwrap_or("VmHWM: unavailable")
        .to_owned();
    Ok((ticks, peak))
}

fn run(dir: &Path, file: &Path, n: usize) -> Result<(), Box<dyn std::error::Error>> {
    if file.exists() {
        return Err("Expected an unused synthetic database path".into());
    }
    let cpu_start = resource_counters()?.0;
    let path = |name| fs::read_to_string(dir.join(name));
    let start = Instant::now();
    let mut db = Connection::open(file)?;
    config(&db)?;
    for s in path("schema.txt")?.lines() {
        db.execute_batch(s)?;
    }
    clock("open", 0, 0, start);
    println!(
        "META\t{}\t{}\t{}\t{}\t{}\t{}",
        scalar(&db, "SELECT sqlite_source_id()")?,
        scalar(&db, "PRAGMA journal_mode")?,
        scalar(&db, "PRAGMA synchronous")?,
        scalar(&db, "PRAGMA page_size")?,
        scalar(&db, "PRAGMA cache_size")?,
        scalar(&db, "PRAGMA wal_autocheckpoint")?
    );
    let seed = path("seed.txt")?.replace("@SIZE@", &n.to_string());
    let start = Instant::now();
    let tx = db.transaction()?;
    for s in seed.lines() {
        tx.execute_batch(s)?;
    }
    tx.commit()?;
    clock("import", 0, n as i64, start);
    for line in path("queries.tsv")?.lines() {
        let fields: Vec<_> = line.split('\t').collect();
        let (op, arg, sql) = (fields[0], fields[2], fields[3]);
        let mut plan = db.prepare(&format!("EXPLAIN QUERY PLAN {sql}"))?;
        if plan.parameter_count() > 0 {
            plan.raw_bind_parameter(1, arg)?;
        }
        let mut rows = plan.raw_query();
        while let Some(row) = rows.next()? {
            println!("P\t{op}\t{}", row.get::<_, String>(3)?);
        }
        for i in -2..12 {
            let start = Instant::now();
            let mut stmt = db.prepare(sql)?;
            if stmt.parameter_count() > 0 {
                stmt.raw_bind_parameter(1, arg)?;
            }
            let cols = stmt.column_count();
            let mut rows = stmt.raw_query();
            let mut digest = 0i64;
            let mut materialized = Vec::new();
            while let Some(r) = rows.next()? {
                if op == "counts" {
                    for c in 0..cols {
                        digest = digest.wrapping_mul(31).wrapping_add(r.get::<_, i64>(c)?);
                    }
                } else {
                    // Retain the entire summary projection through the end of each fetch.
                    let mut values = Vec::with_capacity(cols);
                    for c in 0..cols {
                        values.push(r.get::<_, rusqlite::types::Value>(c)?);
                    }
                    for b in r.get_ref(0)?.as_str()?.bytes() {
                        digest = digest.wrapping_mul(31).wrapping_add(b as i64);
                    }
                    materialized.push(values);
                }
            }
            black_box(&materialized);
            clock(op, i, digest, start);
        }
    }
    for line in path("writes.tsv")?.lines() {
        let (op, sql) = line.split_once('\t').unwrap();
        let reps = if op == "rebuild" { 3 } else { 24 };
        for i in -2..reps {
            let start = Instant::now();
            db.execute_batch(sql)?;
            clock(op, i, 0, start);
        }
    }
    println!(
        "CHECK\t{}\t{}",
        scalar(&db, "PRAGMA quick_check")?,
        scalar(&db, "SELECT count(*) FROM notes")?
    );
    db.execute_batch("PRAGMA wal_checkpoint(TRUNCATE)")?;
    println!("SIZE\t{}", fs::metadata(file)?.len());
    let (ticks, peak) = resource_counters()?;
    println!("RESOURCE_TICKS\t{}\t{}", ticks - cpu_start, peak);
    Ok(())
}
fn main() -> Result<(), Box<dyn std::error::Error>> {
    let a: Vec<_> = env::args().collect();
    run(Path::new(&a[1]), Path::new(&a[2]), a[3].parse()?)
}

// Android 13 SQLite predates this optional diagnostic. -1 means no SQL byte offset.
#[cfg(all(target_os = "android", not(feature = "bundled-engine")))]
#[no_mangle]
pub extern "C" fn sqlite3_error_offset(_connection: *mut std::ffi::c_void) -> std::ffi::c_int {
    -1
}
