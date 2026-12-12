"""Extract Folio's exported schema and DAO statements into one synthetic A/B/C workload."""
import json
import re
from pathlib import Path
import sys

out = Path(sys.argv[1])
out.mkdir(parents=True, exist_ok=True)
root = Path(__file__).resolve().parents[2]
schema = json.loads((root / 'app/schemas/dev.folio.notes.data.db.FolioDatabase/2.json').read_text())['database']
dao = (root / 'app/src/main/java/dev/folio/notes/data/db/Daos.kt').read_text()
def compact(s):
    return ' '.join(s.split())
statements = []
for e in schema['entities']:
    entity_sql = [e['createSql'], *(i['createSql'] for i in e['indices'])]
    statements.extend(s.replace('${TABLE_NAME}', e['tableName']) for s in entity_sql)
def save(name, items):
    (out / name).write_text('\n'.join(map(compact,items))+'\n')
save('schema.txt',statements)
save('indexes.txt',[
    'CREATE INDEX bench_folder ON notes(folderId,isArchived,isTrashed,isPinned DESC,contentUpdatedAtEpochMillis DESC,id)',
    'CREATE INDEX bench_favorites ON notes(isFavorite,isArchived,isTrashed,isPinned DESC,contentUpdatedAtEpochMillis DESC,id)',
    'CREATE INDEX bench_trash ON notes(isTrashed,trashedAtEpochMillis DESC,id)',
])
# Source IDs and timestamps are deliberately reproducible across languages.
save('seed.txt',[
    """WITH RECURSIVE s(i) AS (VALUES(1) UNION ALL SELECT i+1 FROM s WHERE i<96)
       INSERT INTO folders SELECT printf('f%03d',i), 'Árbol '||printf('%03d',i),
       'árbol '||printf('%03d',i),'arbol '||printf('%03d',i),i FROM s""",
    """WITH RECURSIVE s(i) AS (VALUES(1) UNION ALL SELECT i+1 FROM s WHERE i<@SIZE@),
       text(i,title,body) AS (SELECT i,'Café '||printf('%06d',i),
       'Project '||printf('%03d',i%317)||' route_'||printf('%04d',i%9301)||' 10% done '||
       char(10)||'- [ ] Follow up on the walking route.' FROM s)
       INSERT INTO notes SELECT printf('n%06d',i),title,body,substr(body,1,96),
       'cafe '||printf('%06d',i)||char(10)||lower(body),
       CASE WHEN i%11=0 THEN NULL ELSE printf('f%03d',(i%96)+1) END,i,i,
       i%17=0,i%37=0,i%19=0 AND i%29!=0,i%29=0,
       CASE WHEN i%29=0 THEN i END,0,0,1 FROM text""",
    """INSERT INTO reminders(noteId,triggerAtEpochMillis,createdZoneId,scheduleVersion,deliveryState,scheduleState,earlyMinutes,earlyDeliveryState)
       SELECT id,contentUpdatedAtEpochMillis,'UTC',1,'PENDING','SCHEDULED',15,'PENDING' FROM notes WHERE contentUpdatedAtEpochMillis%97=0""",
])
projection = re.search(r'const val NOTE_SUMMARY_SELECT = """(.*?)"""',dao,re.S)[1]
counts = re.search(r'(SELECT COUNT\(CASE.*?FROM notes n LEFT JOIN reminders r ON n.id = r.noteId)',dao,re.S)[1]
queries = []
for name,method,q in [
    ('title','AllActiveNotes','Café 00012'),('content','AllActiveNotes','project 191'),
    ('substring','AllActiveNotes','oject 191'),('accent','AllActiveNotes','CAFÉ 00012'),
    ('folder_search','AllActiveNotes','Árbol 087'),('literal','AllActiveNotes','e_0123'),
    ('folder_list','FolderNotes',''),('favorites','FavoriteNotes',''),
    ('archive','ArchivedNotes',''),('trash','TrashedNotes','')]:
    where = next(where for where,fn in re.findall(r'NOTE_SUMMARY_SELECT \+ """(.*?)"""[\s,)]*fun observe(\w+)',dao,re.S) if method==fn)
    import unicodedata
    key=''.join(c for c in unicodedata.normalize('NFD',q) if not unicodedata.combining(c)).lower()
    arg=key.replace('\\','\\\\').replace('_','\\_').replace('%','\\%')
    sql=compact(projection+where).replace(':hasQuery','1' if q else '0').replace(':escapedQuery','?1').replace(':folderId',"'f009'")
    queries.append('\t'.join((name,q,arg,sql)))
queries.append('counts\t\t\t'+compact(counts))
(out/'queries.tsv').write_text('\n'.join(queries)+'\n')
# SQL batches include both index maintenance and commit. Unique synthetic scratch rows
# are inserted as full copies; searchKey is recalculated on text changes and rebuild.
write_cases = {
    'insert': "INSERT INTO notes SELECT 'write'||(SELECT count(*) FROM notes WHERE id GLOB 'write*'),title,bodyMarkdown,previewText,searchKey,folderId,createdAtEpochMillis,contentUpdatedAtEpochMillis,isPinned,isFavorite,isArchived,isTrashed,trashedAtEpochMillis,wasArchivedBeforeTrash,completedTasks,totalTasks FROM notes WHERE id='n000001'",
    'save': "UPDATE notes SET bodyMarkdown=bodyMarkdown||'x', previewText=substr(bodyMarkdown||'x',1,96),searchKey=replace(lower(title),'é','e')||char(10)||lower(bodyMarkdown||'x'),contentUpdatedAtEpochMillis=contentUpdatedAtEpochMillis+1 WHERE id='n000003'",
    'edit_burst_20': "UPDATE notes SET bodyMarkdown=bodyMarkdown||'x',searchKey=searchKey||'x',contentUpdatedAtEpochMillis=contentUpdatedAtEpochMillis+1 WHERE id='n000004'",
    'rebuild': "UPDATE notes SET searchKey=replace(lower(title),'é','e')||char(10)||lower(bodyMarkdown)",
}
(out/'writes.tsv').write_text(''.join(op+'\t'+('BEGIN;'+(s+';')*20+'COMMIT;' if op=='edit_burst_20' else s)+'\n' for op,s in write_cases.items()))
