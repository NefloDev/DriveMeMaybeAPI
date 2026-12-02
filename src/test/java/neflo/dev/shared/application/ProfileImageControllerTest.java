package neflo.dev.shared.application;

import neflo.dev.group.domain.GroupModel;
import neflo.dev.group.infrastructure.persistence.GroupRepository;
import neflo.dev.shared.security.JwtService;
import neflo.dev.user.domain.UserModel;
import neflo.dev.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.oauth2.client.autoconfigure.servlet.OAuth2ClientWebSecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = ProfileImageController.class, excludeAutoConfiguration = OAuth2ClientWebSecurityAutoConfiguration.class)
@AutoConfigureMockMvc(addFilters = false)
class ProfileImageControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ImageStorageService storage;

    @MockitoBean
    UserRepository userRepo;

    @MockitoBean
    GroupRepository groupRepo;

    @MockitoBean
    JwtService jwtService;

    @MockitoBean
    UserDetailsService userDetailsService;

    private static final UUID USER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID GROUP_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final String STORED_ID = "a1b2c3d4-e5f6-7890-abcd-ef1234567890";

    @TempDir
    Path tempDir;

    private UserModel user;
    private GroupModel group;
    private Authentication auth;
    private Path testImage;

    @BeforeEach
    void setUp() throws IOException {
        user = UserModel.builder()
                .id(USER_ID)
                .email("ana@example.com")
                .name("Ana")
                .nickname("ana")
                .build();
        user.setGroups(Set.of());
        user.setTrips(Set.of());

        group = GroupModel.builder()
                .id(GROUP_ID)
                .name("Riders")
                .groupCode("ABCD-1234")
                .build();
        group.setMembers(Set.of(user));
        group.setTrips(Set.of());

        auth = new UsernamePasswordAuthenticationToken("ana@example.com", null, java.util.Collections.emptyList());

        // Create a real temp file for serve test
        testImage = tempDir.resolve("test.webp");
        testImage.toFile().createNewFile();

        // Set security context for authenticated endpoints
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @Nested
    class ServeImage {

        @Test
        void should_returnImage_when_exists() throws Exception {
            given(storage.resolvePath(STORED_ID)).willReturn(testImage);

            mvc.perform(get("/profile-images/{id}", STORED_ID))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType("image/webp"))
                    .andExpect(header().string("Cache-Control", "max-age=31536000, public"))
                    .andExpect(header().string("ETag", "\"" + STORED_ID + "\""));
        }

        @Test
        void should_return404_when_notExists() throws Exception {
            given(storage.resolvePath("missing")).willReturn(tempDir.resolve("missing.webp"));

            mvc.perform(get("/profile-images/missing"))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    class UpdateUserAvatar {

        @Test
        void should_storeAndReturnUrl_when_validWebP() throws Exception {
            MockMultipartFile file = new MockMultipartFile("file", "avatar.webp", "image/webp", "RIFF....WEBP".getBytes());
            given(userRepo.findByEmail("ana@example.com")).willReturn(Optional.of(user));
            given(userRepo.findById(USER_ID)).willReturn(Optional.of(user));
            given(storage.storeProfileImage(any())).willReturn(STORED_ID);

            MvcResult result = mvc.perform(multipart("/profile-images/user")
                            .file(file)
                            .with(authentication(auth)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.avatarUrl").value("/profile-images/" + STORED_ID))
                    .andReturn();

            verify(userRepo).save(user);
            assertThat(user.getPfp()).isEqualTo(STORED_ID);
        }

        @Test
        void should_throw_when_userNotFound() throws Exception {
            MockMultipartFile file = new MockMultipartFile("file", "avatar.webp", "image/webp", "data".getBytes());
            given(userRepo.findByEmail("ana@example.com")).willReturn(Optional.of(user));
            given(userRepo.findById(USER_ID)).willReturn(Optional.empty());

            mvc.perform(multipart("/profile-images/user")
                            .file(file)
                            .with(authentication(auth)))
                    .andExpect(status().is5xxServerError()); // ImageStorageException not handled globally
        }

        @Test
        void should_deleteOldAvatar_when_updating() throws Exception {
            user.setPfp("old-id");
            MockMultipartFile file = new MockMultipartFile("file", "avatar.webp", "image/webp", "data".getBytes());
            given(userRepo.findByEmail("ana@example.com")).willReturn(Optional.of(user));
            given(userRepo.findById(USER_ID)).willReturn(Optional.of(user));
            given(storage.storeProfileImage(any())).willReturn(STORED_ID);

            mvc.perform(multipart("/profile-images/user")
                            .file(file)
                            .with(authentication(auth)))
                    .andExpect(status().isOk());

            verify(storage).delete("old-id");
        }
    }

    @Nested
    class DeleteUserAvatar {

        @Test
        void should_deleteAvatar_when_exists() throws Exception {
            user.setPfp(STORED_ID);
            given(userRepo.findByEmail("ana@example.com")).willReturn(Optional.of(user));
            given(userRepo.findById(USER_ID)).willReturn(Optional.of(user));

            mvc.perform(delete("/profile-images/user").with(authentication(auth)))
                    .andExpect(status().isOk());

            verify(storage).delete(STORED_ID);
            assertThat(user.getPfp()).isNull();
            verify(userRepo).save(user);
        }

        @Test
        void should_noop_when_noAvatar() throws Exception {
            given(userRepo.findByEmail("ana@example.com")).willReturn(Optional.of(user));
            given(userRepo.findById(USER_ID)).willReturn(Optional.of(user));

            mvc.perform(delete("/profile-images/user").with(authentication(auth)))
                    .andExpect(status().isOk());

            verify(storage).delete(null);
            assertThat(user.getPfp()).isNull();
        }
    }

    @Nested
    class UpdateGroupAvatar {

        @Test
        void should_storeAndReturnUrl_when_member() throws Exception {
            MockMultipartFile file = new MockMultipartFile("file", "avatar.webp", "image/webp", "RIFF....WEBP".getBytes());
            given(userRepo.findByEmail("ana@example.com")).willReturn(Optional.of(user));
            given(groupRepo.findById(GROUP_ID)).willReturn(Optional.of(group));
            given(storage.storeProfileImage(any())).willReturn(STORED_ID);

            mvc.perform(multipart("/profile-images/group/{groupId}", GROUP_ID)
                            .file(file)
                            .with(authentication(auth)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.avatarUrl").value("/profile-images/" + STORED_ID));

            verify(groupRepo).save(group);
            assertThat(group.getPfp()).isEqualTo(STORED_ID);
        }

        @Test
        void should_throw_when_notMember() throws Exception {
            UserModel outsider = UserModel.builder().id(UUID.randomUUID()).email("outsider@test.com").build();
            GroupModel otherGroup = GroupModel.builder().id(GROUP_ID).name("Other").groupCode("CODE").build();
            otherGroup.setMembers(Set.of(outsider));

            MockMultipartFile file = new MockMultipartFile("file", "avatar.webp", "image/webp", "data".getBytes());
            given(userRepo.findByEmail("ana@example.com")).willReturn(Optional.of(user));
            given(groupRepo.findById(GROUP_ID)).willReturn(Optional.of(otherGroup));

            mvc.perform(multipart("/profile-images/group/{groupId}", GROUP_ID)
                            .file(file)
                            .with(authentication(auth)))
                    .andExpect(status().is5xxServerError());
        }

        @Test
        void should_throw_when_groupNotFound() throws Exception {
            MockMultipartFile file = new MockMultipartFile("file", "avatar.webp", "image/webp", "data".getBytes());
            given(userRepo.findByEmail("ana@example.com")).willReturn(Optional.of(user));
            given(groupRepo.findById(GROUP_ID)).willReturn(Optional.empty());

            mvc.perform(multipart("/profile-images/group/{groupId}", GROUP_ID)
                            .file(file)
                            .with(authentication(auth)))
                    .andExpect(status().is5xxServerError());
        }
    }

    @Nested
    class DeleteGroupAvatar {

        @Test
        void should_deleteAvatar_when_member() throws Exception {
            group.setPfp(STORED_ID);
            given(userRepo.findByEmail("ana@example.com")).willReturn(Optional.of(user));
            given(groupRepo.findById(GROUP_ID)).willReturn(Optional.of(group));

            mvc.perform(delete("/profile-images/group/{groupId}", GROUP_ID).with(authentication(auth)))
                    .andExpect(status().isOk());

            verify(storage).delete(STORED_ID);
            assertThat(group.getPfp()).isNull();
            verify(groupRepo).save(group);
        }

        @Test
        void should_throw_when_notMember() throws Exception {
            UserModel outsider = UserModel.builder().id(UUID.randomUUID()).email("outsider@test.com").build();
            GroupModel otherGroup = GroupModel.builder().id(GROUP_ID).name("Other").groupCode("CODE").build();
            otherGroup.setMembers(Set.of(outsider));

            given(userRepo.findByEmail("ana@example.com")).willReturn(Optional.of(user));
            given(groupRepo.findById(GROUP_ID)).willReturn(Optional.of(otherGroup));

            mvc.perform(delete("/profile-images/group/{groupId}", GROUP_ID).with(authentication(auth)))
                    .andExpect(status().is5xxServerError());
        }
    }
}