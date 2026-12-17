package com.example.equipment.lending.adapter.inbound.web;

import com.example.equipment.lending.application.LendingFailure;
import com.example.equipment.lending.application.LendingOperationException;
import com.example.equipment.lending.application.LendingService;
import com.example.equipment.lending.application.query.LendingQueries;
import com.example.equipment.lending.application.query.LendingViews.ManageFilter;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Home, item search and reservation screens for requesters and staff. */
@Controller
class LendingController {

    private final LendingQueries queries;
    private final LendingService lending;

    LendingController(LendingQueries queries, LendingService lending) {
        this.queries = queries;
        this.lending = lending;
    }

    @GetMapping("/")
    String home(Model model) {
        model.addAttribute("dashboard", queries.dashboard());
        return "home";
    }

    @GetMapping("/lending/assets")
    String assets(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String category,
            @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("q", q);
        model.addAttribute("category", category);
        model.addAttribute("categories", queries.categories());
        model.addAttribute("assets", queries.searchAssets(q, category, page));
        return "lending/assets";
    }

    @GetMapping("/lending/assets/{id}")
    String asset(@PathVariable UUID id, Model model) {
        model.addAttribute("availability", queries.availability(id));
        if (!model.containsAttribute("form")) {
            ReservationRequestForm form = new ReservationRequestForm();
            form.setStartDate(LocalDate.now());
            form.setEndDate(LocalDate.now());
            model.addAttribute("form", form);
        }
        return "lending/asset";
    }

    @PostMapping("/lending/assets/{id}/reservations")
    String request(@PathVariable UUID id, @Valid @ModelAttribute("form") ReservationRequestForm form,
            BindingResult binding, Model model, RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            return asset(id, model);
        }
        try {
            UUID reservation = lending.request(id, Objects.requireNonNull(form.getStartDate()),
                    Objects.requireNonNull(form.getEndDate()), form.getPurpose());
            redirect.addFlashAttribute("notice", "予約を申請しました。備品担当の承認をお待ちください。");
            return "redirect:/lending/reservations/" + reservation;
        } catch (LendingOperationException exception) {
            if (exception.failure() == LendingFailure.NOT_FOUND) {
                throw exception;
            }
            model.addAttribute("error", LendingMessages.of(exception.failure()));
            return asset(id, model);
        }
    }

    @GetMapping("/lending/my")
    String my(@RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("reservations", queries.myReservations(page));
        return "lending/my";
    }

    @GetMapping("/lending/reservations/{id}")
    String reservation(@PathVariable UUID id, Model model) {
        model.addAttribute("r", queries.reservation(id));
        return "lending/reservation";
    }

    @PostMapping("/lending/reservations/{id}/cancel")
    String cancelOwn(@PathVariable UUID id, @RequestParam(required = false) @Nullable String reason,
            @RequestParam long version, RedirectAttributes redirect) {
        return LendingResults.run(id, redirect, "予約を取り消しました。", () -> lending.cancelOwn(id, reason, version));
    }

    @GetMapping("/lending/manage")
    String manage(@RequestParam(defaultValue = "OPEN") String filter, @RequestParam(defaultValue = "0") int page,
            Model model) {
        ManageFilter selected = parse(filter);
        model.addAttribute("filter", selected);
        model.addAttribute("filters", ManageFilter.values());
        model.addAttribute("reservations", queries.manage(selected, page));
        return "lending/manage";
    }

    @PostMapping("/lending/manage/reservations/{id}/approve")
    String approve(@PathVariable UUID id, @RequestParam(required = false) @Nullable String comment,
            @RequestParam long version, RedirectAttributes redirect) {
        return LendingResults.run(id, redirect, "予約を承認しました。", () -> lending.approve(id, comment, version));
    }

    @PostMapping("/lending/manage/reservations/{id}/reject")
    String reject(@PathVariable UUID id, @RequestParam(defaultValue = "") String reason, @RequestParam long version,
            RedirectAttributes redirect) {
        return LendingResults.run(id, redirect, "予約を却下しました。", () -> lending.reject(id, reason, version));
    }

    @PostMapping("/lending/manage/reservations/{id}/lend")
    String lend(@PathVariable UUID id, @RequestParam long version, RedirectAttributes redirect) {
        return LendingResults.run(id, redirect, "貸出を記録しました。", () -> lending.lend(id, version));
    }

    @PostMapping("/lending/manage/reservations/{id}/return")
    String returnItem(@PathVariable UUID id, @RequestParam long version, RedirectAttributes redirect) {
        return LendingResults.run(id, redirect, "返却を記録しました。", () -> lending.returnItem(id, version));
    }

    @PostMapping("/lending/manage/reservations/{id}/cancel")
    String cancelByStaff(@PathVariable UUID id, @RequestParam(defaultValue = "") String reason,
            @RequestParam long version, RedirectAttributes redirect) {
        return LendingResults.run(id, redirect, "予約を取り消しました。",
                () -> lending.cancelByStaff(id, reason, version));
    }

    @ExceptionHandler(LendingOperationException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    String notFound(LendingOperationException exception) {
        if (exception.failure() != LendingFailure.NOT_FOUND) {
            throw exception;
        }
        return "error/404";
    }

    private static ManageFilter parse(String filter) {
        try {
            return ManageFilter.valueOf(filter);
        } catch (IllegalArgumentException exception) {
            return ManageFilter.OPEN;
        }
    }

    /** Runs one reservation command and turns rule failures into a message on the detail page. */
    private static final class LendingResults {
        private LendingResults() {
        }

        static String run(UUID id, RedirectAttributes redirect, String notice, Runnable command) {
            try {
                command.run();
                redirect.addFlashAttribute("notice", notice);
            } catch (LendingOperationException exception) {
                if (exception.failure() == LendingFailure.NOT_FOUND) {
                    throw exception;
                }
                redirect.addFlashAttribute("error", LendingMessages.of(exception.failure()));
            }
            return "redirect:/lending/reservations/" + id;
        }
    }
}
