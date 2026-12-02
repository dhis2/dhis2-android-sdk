# Add UserDataStore table to support /api/userDataStore (ANDROSDK-2346)
CREATE TABLE UserDataStore(namespace TEXT NOT NULL, key TEXT NOT NULL, value TEXT, syncState TEXT, deleted INTEGER, PRIMARY KEY(namespace, key));
# Add data set custom forms: DataSet.formType, DataSet.dataEntryForm and the DataEntryForm table (ANDROSDK-2431)
CREATE TABLE DataEntryForm(uid TEXT NOT NULL, code TEXT, name TEXT, displayName TEXT, created TEXT, lastUpdated TEXT, style TEXT, htmlCode TEXT, format INTEGER, PRIMARY KEY(uid));
ALTER TABLE DataSet ADD COLUMN formType TEXT;
ALTER TABLE DataSet ADD COLUMN dataEntryForm TEXT;
