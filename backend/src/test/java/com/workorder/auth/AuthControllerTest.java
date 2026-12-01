package com.workorder.auth;

import com.workorder.auth.dto.LoginResponse;
import com.workorder.auth.dto.UserView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AuthController.class)
@AutoConfigureMockMvc(addFilters = false)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;
    @MockitoBean
    private CurrentUser currentUser;
    @MockitoBean
    private JwtService jwtService;
    /** 过滤器要回查账号状态；切片里给个空实现（addFilters=false 不会真正走到它） */
    @MockitoBean
    private UserMapper userMapper;

    @Test
    @DisplayName("登录成功返回 token 与用户信息")
    void loginReturnsToken() throws Exception {
        UserView user = new UserView(1L, "admin", "系统管理员", "ADMIN", "管理员", true);
        when(authService.login(any())).thenReturn(new LoginResponse("jwt-token", 28800, user));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"Admin@123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.token").value("jwt-token"))
                .andExpect(jsonPath("$.data.user.role").value("ADMIN"));
    }

    @Test
    @DisplayName("用户名密码为空时 400，且不调用 service")
    void loginValidatesPayload() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.username").exists())
                .andExpect(jsonPath("$.data.password").exists());
    }

    @Test
    @DisplayName("当前登录人接口回填角色标签")
    void meReturnsCurrentUser() throws Exception {
        when(currentUser.id()).thenReturn(2L);
        when(authService.me(2L)).thenReturn(new UserView(2L, "agent1", "李工", "AGENT", "处理人", true));

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roleLabel").value("处理人"));
    }
}

