package com.bookworm.member.web;

import com.bookworm.contract.api.MembersApi;
import com.bookworm.contract.model.MemberProfile;
import com.bookworm.contract.model.RegisterMemberRequest;
import com.bookworm.member.account.MemberProfileData;
import com.bookworm.member.account.MemberProfileService;
import com.bookworm.member.account.MemberRegistrationService;
import com.bookworm.member.account.RegisterMemberCommand;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MemberController implements MembersApi {

    private static final URI CURRENT_MEMBER_PROFILE = URI.create("/api/v1/members/me");

    private final MemberRegistrationService registrationService;
    private final MemberProfileService profileService;

    public MemberController(MemberRegistrationService registrationService, MemberProfileService profileService) {
        this.registrationService = registrationService;
        this.profileService = profileService;
    }

    @Override
    public ResponseEntity<MemberProfile> registerMember(RegisterMemberRequest request) {
        MemberProfileData profile = registrationService.register(
                new RegisterMemberCommand(request.getUsername(), request.getPassword(), request.getContactEmail()));
        return ResponseEntity.created(CURRENT_MEMBER_PROFILE).body(toContract(profile));
    }

    @Override
    public ResponseEntity<MemberProfile> getCurrentMember() {
        return ResponseEntity.ok(toContract(profileService.getCurrentMember()));
    }

    private static MemberProfile toContract(MemberProfileData profile) {
        MemberProfile response = new MemberProfile(profile.id(), profile.username());
        response.setContactEmail(profile.contactEmail());
        return response;
    }
}
