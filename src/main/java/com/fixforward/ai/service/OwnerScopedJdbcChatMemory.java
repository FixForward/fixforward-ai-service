package com.fixforward.ai.service;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.UUID;
/** Spring AI ChatMemory backed by existing AI conversations, always owner-scoped. */
@Component
public class OwnerScopedJdbcChatMemory implements ChatMemory {
    private final JdbcTemplate jdbc;
    public OwnerScopedJdbcChatMemory(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @Override @Transactional
    public void add(String conversationId,List<Message> messages){
        Context c=parse(conversationId);
        Integer exists=jdbc.queryForObject("SELECT COUNT(*) FROM conversations WHERE id=? AND owner_user_id=?",Integer.class,c.conversationId(),c.ownerId());
        if(exists==null||exists!=1)throw new IllegalArgumentException("Conversation does not belong to the authenticated customer.");
        jdbc.queryForObject("SELECT id FROM conversations WHERE id=? AND owner_user_id=? FOR UPDATE",
            (rs,row)->rs.getObject(1,UUID.class),c.conversationId(),c.ownerId());
        Long sequence=jdbc.queryForObject("SELECT COALESCE(MAX(sequence_number),0) FROM conversation_messages WHERE conversation_id=?",Long.class,c.conversationId());
        long next=sequence==null?1:sequence+1;
        for(Message message:messages){
            String content=message.getText();if(content==null||content.isBlank())continue;
            String role=message.getMessageType().name();
            if(!List.of("SYSTEM","USER","ASSISTANT","TOOL").contains(role))role="ASSISTANT";
            jdbc.update("""
                INSERT INTO conversation_messages(id,conversation_id,sequence_number,role,content,created_at)
                VALUES(?,?,?,?,?,CURRENT_TIMESTAMP)
                """,UUID.randomUUID(),c.conversationId(),next++,role,content);
        }
        jdbc.update("UPDATE conversations SET updated_at=CURRENT_TIMESTAMP WHERE id=? AND owner_user_id=?",c.conversationId(),c.ownerId());
    }
    @Override @Transactional(readOnly=true)
    public List<Message> get(String conversationId){
        Context c=parse(conversationId);
        return jdbc.query("""
            SELECT m.role,m.content FROM conversation_messages m
            JOIN conversations c ON c.id=m.conversation_id
            WHERE m.conversation_id=? AND c.owner_user_id=? ORDER BY m.sequence_number ASC
            """,(rs,row)->toMessage(rs.getString("role"),rs.getString("content")),c.conversationId(),c.ownerId());
    }
    @Override @Transactional
    public void clear(String conversationId){
        Context c=parse(conversationId);
        jdbc.update("""
            DELETE FROM conversation_messages m USING conversations c
            WHERE m.conversation_id=c.id AND c.id=? AND c.owner_user_id=?
            """,c.conversationId(),c.ownerId());
    }
    private Message toMessage(String role,String content){
        return switch(role){case "SYSTEM"->new SystemMessage(content);case "USER"->new UserMessage(content);
            case "TOOL"->new AssistantMessage("[Tool result] "+content);default->new AssistantMessage(content);};
    }
    private Context parse(String value){
        if(value==null)throw new IllegalArgumentException("Owner-scoped conversation ID is required.");
        String[] parts=value.split(":",-1);if(parts.length!=2)throw new IllegalArgumentException("Invalid owner-scoped conversation ID.");
        try{return new Context(UUID.fromString(parts[0]),UUID.fromString(parts[1]));}
        catch(RuntimeException ex){throw new IllegalArgumentException("Invalid owner-scoped conversation ID.",ex);}
    }
    public static String key(UUID ownerId,UUID conversationId){return ownerId+":"+conversationId;}
    private record Context(UUID ownerId,UUID conversationId){}
}
