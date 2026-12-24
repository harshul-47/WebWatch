package com.webwatch;

import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import java.util.UUID;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"webwatch.monitoring.enabled=false"})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class AccountMonitorIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    record Session(MockHttpSession session,String csrf) {}
    Session csrf(MockHttpSession s) throws Exception {
        var req=get("/api/csrf");if(s!=null)req.session(s);
        var r=mvc.perform(req).andExpect(status().isOk()).andReturn();
        return new Session((MockHttpSession)r.getRequest().getSession(false),json.readTree(r.getResponse().getContentAsString()).get("token").asText());
    }
    Session registerAndLogin(String email) throws Exception {
        Session a=csrf(null);
        mvc.perform(post("/api/register").session(a.session()).header("X-CSRF-TOKEN",a.csrf())
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(java.util.Map.of("email",email,"password","Test-password-123"))))
            .andExpect(status().isCreated());
        var login=mvc.perform(post("/api/login").session(a.session()).header("X-CSRF-TOKEN",a.csrf())
            .contentType(MediaType.APPLICATION_FORM_URLENCODED).param("username",email).param("password","Test-password-123"))
            .andExpect(status().isNoContent()).andReturn();
        return csrf((MockHttpSession)login.getRequest().getSession(false));
    }
    @Test void accountsCanOnlyAccessTheirOwnMonitors() throws Exception {
        mvc.perform(get("/api/monitors")).andExpect(status().isUnauthorized());
        Session a=registerAndLogin(UUID.randomUUID()+"@example.com");
        Session b=registerAndLogin(UUID.randomUUID()+"@example.com");
        var create=mvc.perform(post("/api/monitors").session(a.session()).header("X-CSRF-TOKEN",a.csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Example\",\"url\":\"https://example.com/health\",\"authorized\":true,\"intervalSeconds\":300}"))
            .andExpect(status().isCreated()).andReturn();
        long id=json.readTree(create.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(get("/api/monitors").session(a.session())).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id));
        mvc.perform(get("/api/monitors").session(b.session())).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/monitors/"+id+"/checks").session(b.session())).andExpect(status().isNotFound());
        mvc.perform(delete("/api/monitors/"+id).session(b.session()).header("X-CSRF-TOKEN",b.csrf())).andExpect(status().isNotFound());
        mvc.perform(get("/api/monitors/"+id+"/analytics").session(a.session())).andExpect(status().isOk()).andExpect(jsonPath("$.checks").value(0));
        mvc.perform(get("/api/monitors/"+id+"/analytics").session(b.session())).andExpect(status().isNotFound());
        mvc.perform(patch("/api/monitors/"+id+"/publication").session(b.session()).header("X-CSRF-TOKEN",b.csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"published\":true}")).andExpect(status().isNotFound());
        var pub=mvc.perform(patch("/api/monitors/"+id+"/publication").session(a.session()).header("X-CSRF-TOKEN",a.csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"published\":true}")).andExpect(status().isOk()).andReturn();
        String publicToken=json.readTree(pub.getResponse().getContentAsString()).get("token").asText();
        mvc.perform(get("/api/public/status/"+publicToken)).andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Example")).andExpect(jsonPath("$.target_url").doesNotExist());
        mvc.perform(patch("/api/monitors/"+id+"/publication").session(a.session()).header("X-CSRF-TOKEN",a.csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"published\":false}")).andExpect(status().isOk());
        mvc.perform(get("/api/public/status/"+publicToken)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/monitors/"+id).session(a.session())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/monitors/"+id).session(a.session()).header("X-CSRF-TOKEN",a.csrf())).andExpect(status().isNoContent());
    }
}
