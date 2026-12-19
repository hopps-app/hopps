package app.hopps.chatbot.hoppler.shared.org;

import jakarta.ws.rs.InternalServerErrorException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrgUserGatewayTest {

    private final OrgUserClient client = Mockito.mock(OrgUserClient.class);
    private final OrgUserGateway gateway = new OrgUserGateway(client);

    @Test
    void returnsTheOrganizationOfTheCaller() {
        Mockito.when(client.getMyOrganization()).thenReturn(new UserOrganization(7L, "Testverein"));

        assertEquals("Testverein", gateway.findMyOrganization().orElseThrow().name());
    }

    @Test
    void accountWithoutOrganizationIsEmptyNotAnError() {
        Mockito.doThrow(new ForbiddenException()).when(client).getMyOrganization();
        assertTrue(gateway.findMyOrganization().isEmpty());

        Mockito.doThrow(new NotFoundException()).when(client).getMyOrganization();
        assertTrue(gateway.findMyOrganization().isEmpty());
    }

    @Test
    void otherFailuresSurface() {
        Mockito.doThrow(new InternalServerErrorException()).when(client).getMyOrganization();

        assertThrows(InternalServerErrorException.class, gateway::findMyOrganization);
    }
}
