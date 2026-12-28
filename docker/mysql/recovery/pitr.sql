-- Only the isolated PITR instance needs to apply verified row events.
-- mysqlbinlog sets restricted session variables before emitting DDL and BINLOG.
GRANT REPLICATION_APPLIER, SESSION_VARIABLES_ADMIN ON *.* TO 'doan1_import'@'%';
GRANT UPDATE, DELETE ON `doan1\_identity`.* TO 'doan1_import'@'%';
GRANT UPDATE, DELETE ON `doan1\_profile`.* TO 'doan1_import'@'%';
GRANT UPDATE, DELETE ON `doan1\_catalog`.* TO 'doan1_import'@'%';
GRANT UPDATE, DELETE ON `doan1\_booking`.* TO 'doan1_import'@'%';
GRANT UPDATE, DELETE ON `doan1\_notification`.* TO 'doan1_import'@'%';
GRANT UPDATE, DELETE ON `doan1\_review`.* TO 'doan1_import'@'%';
