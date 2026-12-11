package com.fixforward.ai.service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
/** Resolves immutable, database-versioned system prompts by active key. */
@Service
public class PromptVersionService {
    public record VersionedPrompt(String promptKey,String version,String systemPrompt) {}
    private final JdbcTemplate jdbc;
    public PromptVersionService(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @Transactional(readOnly=true)
    public VersionedPrompt getActive(String promptKey) {
        return jdbc.query("""
                SELECT prompt_key,version,system_prompt FROM ai_prompt_templates
                WHERE prompt_key=? AND is_active=TRUE
                """,rs->{
                    if(!rs.next()) throw new IllegalStateException("No active prompt version for "+promptKey);
                    return new VersionedPrompt(rs.getString("prompt_key"),rs.getString("version"),rs.getString("system_prompt"));
                },promptKey);
    }
}
