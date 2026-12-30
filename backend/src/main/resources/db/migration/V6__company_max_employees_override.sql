ALTER TABLE companies
    ADD COLUMN IF NOT EXISTS max_employees_override INTEGER;
