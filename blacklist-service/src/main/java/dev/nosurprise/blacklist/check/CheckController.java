package dev.nosurprise.blacklist.check;

import dev.nosurprise.blacklist.entry.BlacklistEntry;
import dev.nosurprise.blacklist.entry.BlacklistService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Внутренний API для других сервисов (BLACKLIST.md §4): только по служебному ключу X-Service-Key,
 * снаружи через nginx недоступен. POST, а не GET: ФИО и телефон не должны попадать в URL и access-логи.
 */
@Tag(name = "Внутренний API")
@SecurityRequirement(name = "serviceKey")
@RestController
@RequestMapping("/internal/v1/checks")
public class CheckController {

    private final BlacklistService blacklist;

    public CheckController(BlacklistService blacklist) {
        this.blacklist = blacklist;
    }

    @Operation(summary = "Есть ли человек в активном чёрном списке")
    @PostMapping
    public CheckResponse check(@Valid @RequestBody CheckRequest request) {
        List<BlacklistEntry> matches = blacklist.findMatches(request.phone(), request.lastName(),
                request.firstName(), request.middleName(), request.birthDate());
        return new CheckResponse(!matches.isEmpty(), matches.stream().map(BlacklistEntry::getId).toList());
    }
}
