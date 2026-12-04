CREATE TABLE hmcts_data_override (
     id SERIAL PRIMARY KEY,
     data_type VARCHAR(50) NOT NULL,
     field VARCHAR(255) NOT NULL,
     hmpps_id VARCHAR(255),
     hmcts_id VARCHAR(255),
     hmcts_value TEXT,
     hmpps_value TEXT
);


CREATE INDEX hmcts_data_override_hmpps_id_idx
    ON hmcts_data_override (hmpps_id);

CREATE INDEX hmcts_data_override_hmcts_id_idx
    ON hmcts_data_override (hmcts_id);

CREATE INDEX hmcts_data_override_data_type_idx
    ON hmcts_data_override (data_type);