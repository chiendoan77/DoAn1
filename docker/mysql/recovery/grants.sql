-- The official image creates doan1_import before running these grants.
-- SHOW DATABASES is needed to reject a target with any pre-existing application schema.
GRANT SHOW DATABASES ON *.* TO 'doan1_import'@'%';
GRANT CREATE, ALTER, DROP, INDEX, INSERT, SELECT, REFERENCES, LOCK TABLES ON `doan1\_identity`.* TO 'doan1_import'@'%';
GRANT CREATE, ALTER, DROP, INDEX, INSERT, SELECT, REFERENCES, LOCK TABLES ON `doan1\_profile`.* TO 'doan1_import'@'%';
GRANT CREATE, ALTER, DROP, INDEX, INSERT, SELECT, REFERENCES, LOCK TABLES ON `doan1\_catalog`.* TO 'doan1_import'@'%';
GRANT CREATE, ALTER, DROP, INDEX, INSERT, SELECT, REFERENCES, LOCK TABLES ON `doan1\_booking`.* TO 'doan1_import'@'%';
GRANT CREATE, ALTER, DROP, INDEX, INSERT, SELECT, REFERENCES, LOCK TABLES ON `doan1\_notification`.* TO 'doan1_import'@'%';
GRANT CREATE, ALTER, DROP, INDEX, INSERT, SELECT, REFERENCES, LOCK TABLES ON `doan1\_review`.* TO 'doan1_import'@'%';
