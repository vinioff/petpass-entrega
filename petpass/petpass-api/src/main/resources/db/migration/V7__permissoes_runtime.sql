DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'petpass_app') THEN
        REVOKE ALL ON TABLE flyway_schema_history FROM petpass_app;
        REVOKE INSERT, UPDATE, DELETE ON TABLE planos, servicos, plano_servicos FROM petpass_app;
    END IF;
END
$$;
