-- Enforce the immutable prompt-version contract at the database boundary.
-- Only activation state may change when promoting/deactivating a version.
CREATE FUNCTION prevent_ai_prompt_template_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Prompt versions are immutable and cannot be deleted'
            USING ERRCODE = '55000';
    END IF;

    IF NEW.id IS DISTINCT FROM OLD.id
       OR NEW.prompt_key IS DISTINCT FROM OLD.prompt_key
       OR NEW.version IS DISTINCT FROM OLD.version
       OR NEW.system_prompt IS DISTINCT FROM OLD.system_prompt
       OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
        RAISE EXCEPTION 'Prompt version identity and content are immutable'
            USING ERRCODE = '55000';
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_ai_prompt_templates_immutable
BEFORE UPDATE OR DELETE ON ai_prompt_templates
FOR EACH ROW
EXECUTE FUNCTION prevent_ai_prompt_template_mutation();
