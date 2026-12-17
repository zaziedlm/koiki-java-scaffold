package com.example.equipment.member.adapter.inbound.web;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.LinkedHashSet;
import java.util.Set;

/** HTML form objects of the member screens. Validation here is about shape only. */
final class MemberForms {

    private MemberForms() {
    }

    /** New user. */
    static class RegisterForm {
        @NotBlank(message = "メールアドレスを入力してください。")
        @Email(message = "メールアドレスの形式が正しくありません。")
        @Size(max = 320, message = "メールアドレスは320文字以内で入力してください。")
        private String email = "";

        @NotBlank(message = "表示名を入力してください。")
        @Size(max = 100, message = "表示名は100文字以内で入力してください。")
        private String displayName = "";

        @Size(min = 15, max = 128, message = "パスワードは15〜128文字で入力してください。")
        private String password = "";

        private String confirmPassword = "";

        private Set<String> roles = new LinkedHashSet<>(Set.of("EQUIPMENT_USER"));

        @AssertTrue(message = "確認用パスワードが一致しません。")
        public boolean isPasswordConfirmed() {
            return password.equals(confirmPassword);
        }

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public String getDisplayName() {
            return displayName;
        }

        public void setDisplayName(String displayName) {
            this.displayName = displayName;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public String getConfirmPassword() {
            return confirmPassword;
        }

        public void setConfirmPassword(String confirmPassword) {
            this.confirmPassword = confirmPassword;
        }

        public Set<String> getRoles() {
            return roles;
        }

        public void setRoles(Set<String> roles) {
            this.roles = roles;
        }
    }

    /** New password for an existing user. */
    static class PasswordForm {
        @Size(min = 15, max = 128, message = "パスワードは15〜128文字で入力してください。")
        private String password = "";

        private String confirmPassword = "";

        private long version;

        @AssertTrue(message = "確認用パスワードが一致しません。")
        public boolean isPasswordConfirmed() {
            return password.equals(confirmPassword);
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public String getConfirmPassword() {
            return confirmPassword;
        }

        public void setConfirmPassword(String confirmPassword) {
            this.confirmPassword = confirmPassword;
        }

        public long getVersion() {
            return version;
        }

        public void setVersion(long version) {
            this.version = version;
        }
    }
}
