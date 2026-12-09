//package com.qicard.docstore.modules.auth.service;
//
//import com.qicard.docstore.modules.users.entity.User;
//import com.qicard.docstore.modules.users.enums.UserStatus;
//import com.qicard.docstore.modules.users.repository.UserRepository;
//import lombok.RequiredArgsConstructor;
//import org.springframework.security.core.authority.SimpleGrantedAuthority;
//import org.springframework.security.core.userdetails.*;
//import org.springframework.stereotype.Service;
//
//import java.util.UUID;
//
//@Service
//@RequiredArgsConstructor
//public class UserDetailsServiceImpl implements UserDetailsService {
//
//    private final UserRepository userRepository;
//
//    @Override
//    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
//        // "username" here is the JWT subject claim — the user's UUID (see JwtService).
//        UUID userId;
//        try {
//            userId = UUID.fromString(username);
//        } catch (IllegalArgumentException e) {
//            throw new UsernameNotFoundException("Invalid user id: " + username);
//        }
//
//        User user = userRepository.findById(userId)
//                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
//
//        return org.springframework.security.core.userdetails.User
//                .withUsername(user.getId().toString())
//                .password(user.getPasswordHash() != null ? user.getPasswordHash() : "")
//                .authorities(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
//                .disabled(user.getStatus() == UserStatus.SUSPENDED || user.getStatus() == UserStatus.DELETED)
//                .build();
//    }
//
//}
