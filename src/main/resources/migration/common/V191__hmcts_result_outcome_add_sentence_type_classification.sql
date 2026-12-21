ALTER TABLE hmcts_result_code ADD COLUMN sentence_type_classification VARCHAR;

UPDATE hmcts_result_code SET sentence_type_classification = 'STANDARD' WHERE result_code in ('IMP', 'YOI', 'SSI', 'SSIV', 'SSID', 'SSIVD');
UPDATE hmcts_result_code SET sentence_type_classification = 'DTO' WHERE result_code = 'DTO';
UPDATE hmcts_result_code SET sentence_type_classification = 'EXTENDED' WHERE result_code in ('EXTDVSU', 'EXTDVS', 'EXTIVS', 'STSDY', 'STSI');
UPDATE hmcts_result_code SET sentence_type_classification = 'SOPC' WHERE result_code in ('SPECCC', 'SPECC', 'SPECCD');
UPDATE hmcts_result_code SET sentence_type_classification = 'INDETERMINATE' WHERE result_code = 'MLI';