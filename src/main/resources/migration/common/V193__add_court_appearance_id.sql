DELETE FROM hmcts_data_override WHERE id > 0;

ALTER TABLE hmcts_data_override ADD COLUMN court_appearance_uuid UUID;
