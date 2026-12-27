package app.hopps.bommel.domain;

import app.hopps.member.domain.Member;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;

import java.io.IOException;

/**
 * Writes a member that another entity refers to as {@code {"id": ...}} only. Whoever can read the referring entity
 * learns which member it is, but nothing from their account: an invited person who has not joined yet can be referenced
 * before the inviting organization may see anything about them, and their account may be older than the invitation.
 */
public class MemberReferenceSerializer extends JsonSerializer<Member> {

    @Override
    public void serialize(Member member, JsonGenerator generator, SerializerProvider provider) throws IOException {
        generator.writeStartObject();
        generator.writeNumberField("id", member.id);
        generator.writeEndObject();
    }
}
