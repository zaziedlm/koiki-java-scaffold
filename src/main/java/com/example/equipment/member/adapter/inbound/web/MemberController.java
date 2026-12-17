package com.example.equipment.member.adapter.inbound.web;

import com.example.equipment.member.adapter.inbound.web.MemberForms.PasswordForm;
import com.example.equipment.member.adapter.inbound.web.MemberForms.RegisterForm;
import com.example.equipment.member.application.MemberAdministration;
import com.example.equipment.member.application.MemberFailure;
import com.example.equipment.member.application.MemberOperationException;
import com.example.equipment.member.application.MemberViews.MemberDetail;
import com.example.equipment.member.application.MemberViews.NewMember;
import jakarta.validation.Valid;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 利用者管理 screens. */
@Controller
@RequestMapping("/members")
class MemberController {

    private final MemberAdministration members;

    MemberController(MemberAdministration members) {
        this.members = members;
    }

    @GetMapping
    String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page,
            Model model) {
        model.addAttribute("q", q);
        model.addAttribute("members", members.search(q, page));
        return "member/list";
    }

    @GetMapping("/new")
    String newMember(Model model) {
        model.addAttribute("form", new RegisterForm());
        model.addAttribute("roles", members.roles());
        return "member/new";
    }

    @PostMapping
    String register(@Valid @ModelAttribute("form") RegisterForm form, BindingResult binding, Model model,
            RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            char[] password = form.getPassword().toCharArray();
            try {
                UUID id = members.register(new NewMember(form.getEmail(), form.getDisplayName(), password,
                        form.getRoles()));
                redirect.addFlashAttribute("notice", "利用者を登録しました。");
                return "redirect:/members/" + id;
            } catch (MemberOperationException exception) {
                model.addAttribute("error", message(exception.failure()));
            } finally {
                Arrays.fill(password, '\0');
            }
        }
        form.setPassword("");
        form.setConfirmPassword("");
        model.addAttribute("roles", members.roles());
        return "member/new";
    }

    @GetMapping("/{id}")
    String detail(@PathVariable UUID id, Model model) {
        MemberDetail member = members.find(id);
        model.addAttribute("member", member);
        model.addAttribute("roles", members.roles());
        if (!model.containsAttribute("passwordForm")) {
            PasswordForm passwordForm = new PasswordForm();
            passwordForm.setVersion(member.identityVersion());
            model.addAttribute("passwordForm", passwordForm);
        }
        return "member/detail";
    }

    @PostMapping("/{id}/rename")
    String rename(@PathVariable UUID id, @RequestParam String displayName, @RequestParam long version,
            RedirectAttributes redirect) {
        return run(id, redirect, "表示名を変更しました。", () -> members.rename(id, displayName, version));
    }

    @PostMapping("/{id}/roles")
    String roles(@PathVariable UUID id, @RequestParam(required = false) Set<String> roles,
            @RequestParam long version, RedirectAttributes redirect) {
        Set<String> selected = roles == null ? Set.of() : roles;
        return run(id, redirect, "ロールを変更しました。対象の利用者は再ログインが必要です。",
                () -> members.changeRoles(id, selected, version));
    }

    @PostMapping("/{id}/status")
    String status(@PathVariable UUID id, @RequestParam boolean active, @RequestParam long version,
            RedirectAttributes redirect) {
        return run(id, redirect, active ? "利用者を有効にしました。" : "利用者を無効にしました。",
                () -> members.changeStatus(id, active, version));
    }

    @PostMapping("/{id}/password")
    String password(@PathVariable UUID id, @Valid @ModelAttribute("passwordForm") PasswordForm form,
            BindingResult binding, Model model, RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            form.setPassword("");
            form.setConfirmPassword("");
            return detail(id, model);
        }
        char[] password = form.getPassword().toCharArray();
        try {
            return run(id, redirect, "パスワードを再設定しました。",
                    () -> members.resetPassword(id, password, form.getVersion()));
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    @ExceptionHandler(MemberOperationException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    String notFound(MemberOperationException exception) {
        if (exception.failure() != MemberFailure.NOT_FOUND) {
            throw exception;
        }
        return "error/404";
    }

    private String run(UUID id, RedirectAttributes redirect, String notice, Runnable operation) {
        try {
            operation.run();
            redirect.addFlashAttribute("notice", notice);
        } catch (MemberOperationException exception) {
            if (exception.failure() == MemberFailure.NOT_FOUND) {
                throw exception;
            }
            redirect.addFlashAttribute("error", message(exception.failure()));
        }
        return "redirect:/members/" + id;
    }

    private static String message(MemberFailure failure) {
        return switch (failure) {
            case INVALID_INPUT -> "入力内容を確認してください。パスワードは15文字以上で、"
                    + "漏洩が確認されているものは使えません。";
            case DUPLICATE_EMAIL -> "このメールアドレスは既に登録されています。";
            case NOT_FOUND -> "利用者が見つかりません。";
            case CONCURRENT_MODIFICATION -> "他の操作で利用者が更新されました。画面を開き直してください。";
            case SELF_LOCKOUT -> "自分自身の管理者ロールの解除や無効化はできません。";
            case DEPENDENCY_FAILURE -> "パスワード確認サービス等に接続できませんでした。時間をおいてお試しください。";
        };
    }
}
