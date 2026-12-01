package kz.iitu.springlab;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ShelfApiSecurityTests {
    @Autowired MockMvc mvc;

    @Test
    @WithAnonymousUser
    void anonymousMustLogIn() throws Exception {
        mvc.perform(get("/api/shelves/A1"))
                .andExpect(status().isFound()).andExpect(redirectedUrl("/login"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void userReadsTheLayout() throws Exception {
        mvc.perform(get("/api/shelves/A1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A1"))
                .andExpect(jsonPath("$.slots[2].lowStock").value(true));
    }

    @Test
    @WithMockUser(roles = "USER")
    void missingShelfIsProblemDetail404() throws Exception {
        mvc.perform(get("/api/shelves/Z9"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Shelf not found"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void userCannotChangeStock() throws Exception {
        mvc.perform(put("/api/shelves/A1/slots/1/quantity").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":4}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = {"USER", "ADMIN"})
    void adminChangesStockWithCsrfOnly() throws Exception {
        mvc.perform(put("/api/shelves/A1/slots/1/quantity")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":4}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/shelves/A1/slots/1/quantity").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":4}"))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(roles = {"USER", "ADMIN"})
    void proxiedAlertReturnsBeforeTheAlertRuns() throws Exception {
        mvc.perform(post("/api/shelves/A1/slots/3/alert").with(csrf()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.mode").value("proxy"))
                .andExpect(jsonPath("$.requestThread").value(not(startsWith("async-"))));
    }

    @Test
    @WithMockUser(roles = {"USER", "ADMIN"})
    void slowEndpointIsDeniedOutsideThePerfProfile() throws Exception {
        mvc.perform(get("/api/slow")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void healthIsPublicButCachesAreNot() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/actuator/caches")).andExpect(status().isFound());
    }
}
