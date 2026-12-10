ALTER TABLE login_histories
    ADD CONSTRAINT fk_login_histories_employee_number
    FOREIGN KEY (employee_number) REFERENCES users (employee_number);