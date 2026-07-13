CREATE TABLE leave_balances (
    id UUID PRIMARY KEY,
    employee_id UUID NOT NULL REFERENCES employees(id),
    leave_type VARCHAR(20) NOT NULL CHECK (leave_type IN ('ANNUAL', 'CONDOLENCE', 'MARRIAGE', 'BEREAVEMENT')),
    fiscal_year INT NOT NULL,
    total_days DECIMAL(3,1) NOT NULL,
    used_days DECIMAL(3,1) NOT NULL DEFAULT 0,
    carried_days DECIMAL(3,1) NOT NULL DEFAULT 0,
    expires_at DATE NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_leave_balance UNIQUE (employee_id, leave_type, fiscal_year)
);

CREATE INDEX idx_leave_balances_employee ON leave_balances(employee_id);
