"""Validate paired observations and export portable benchmark evidence."""
import csv
import math
import statistics
import sys
from pathlib import Path

raw, tables = map(Path, sys.argv[1:])
tables.mkdir(parents=True, exist_ok=True)
rows, resources, plans, digests = [], [], [], []
settings = set()
for size in (1000, 10000, 50000, 100000):
    expected = {}
    for mode in ('room', 'indexed', 'rust'):
        fields = [l.split('\t') for l in (raw / f'{mode}-{size}.tsv').read_text().splitlines()]
        values = {}
        check = next(f[1:] for f in fields if f[0] == 'CHECK')
        assert check == ['ok', str(size+26)], (mode, size, check)
        params = next(tuple(f[1:]) for f in fields if f[0] == 'META')
        assert params[1:] == ('wal', '2', '4096', '-4096', '100'), params
        settings.add(params)
        for f in fields:
            if f[0] == 'P':
                plans.append([size, mode, *f[1:]])
            if f[0] != 'S' or int(f[2]) < 0:
                continue
            name, ns, signature = f[1], int(f[3]), int(f[4])
            assert signature == expected.setdefault(name, signature), (size, mode, name)
            values.setdefault(name, []).append(ns/1_000_000)
        for name, times in values.items():
            times.sort()
            def percentile(fraction):
                return times[math.ceil(fraction * len(times))-1]
            rows.append([size, mode, name, len(times), round(statistics.median(times),4),
                         round(percentile(.95),4) if len(times)>=10 else '',
                         round(percentile(.99),4) if len(times)>=100 else '', round(max(times),4)])
            if name in ('title','content','folder_search','substring','accent','literal','folder_list','archive','trash','favorites','counts'):
                digests.append([size,mode,name,expected[name]])
        memory = next(f for f in fields if f[0].startswith('RESOURCE'))
        cpu = int(memory[1]) * (10 if memory[0]=='RESOURCE_TICKS' else 1)
        kib = int(memory[-1].strip().split()[0])
        disk = next(int(f[1]) for f in fields if f[0]=='SIZE')
        resources.append([size,mode,disk,kib,cpu])
assert len(settings)==1, settings
for filename, header, data in [
    ('latencies.csv', ('notes','backend','workload','samples','median_ms','p95_ms','p99_ms','max_ms'),rows),
    ('resources.csv', ('notes','backend','database_bytes','peak_process_rss_kib','process_cpu_ms'),resources),
    ('plans.csv', ('notes','backend','query','detail'),plans),
    ('signatures.csv', ('notes','backend','query','ordered_id_or_counts_hash'),digests),
]:
    with (tables/filename).open('w') as output:
        writer=csv.writer(output,lineterminator='\n')
        writer.writerow(header)
        writer.writerows(data)
print(f'Validated {len(resources)} databases and {len(digests)} ordered query signatures.')
