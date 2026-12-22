package com.restaurant.backend.controller;

import com.restaurant.backend.dto.TableSessionDtos.SessionResponse;
import com.restaurant.backend.dto.TableSessionDtos.SettleRequest;
import com.restaurant.backend.dto.TableSessionDtos.SplitSettleRequest;
import com.restaurant.backend.dto.TableSessionDtos.TransferRequest;
import com.restaurant.backend.service.TableSessionService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Staff billing: active table sessions, bill requests and settlement.
 */
@RestController
@RequestMapping("/api/admin/table-sessions")
@CrossOrigin(origins = "*")
public class AdminTableSessionController {

    private final TableSessionService tableSessionService;

    public AdminTableSessionController(TableSessionService tableSessionService) {
        this.tableSessionService = tableSessionService;
    }

    @GetMapping
    public List<SessionResponse> getSessions(
            @RequestParam(defaultValue = "true") boolean activeOnly) {
        return tableSessionService.getSessions(activeOnly);
    }

    @GetMapping("/{id}")
    public SessionResponse getSession(@PathVariable Long id) {
        return tableSessionService.getSession(id);
    }

    @GetMapping("/table/{tableId}/current")
    public SessionResponse getCurrentForTable(@PathVariable Long tableId) {
        return tableSessionService.getCurrentForTable(tableId);
    }

    @PostMapping("/{id}/request-bill")
    public SessionResponse requestBill(@PathVariable Long id) {
        return tableSessionService.requestBill(id);
    }

    @PostMapping("/{id}/settle")
    public SessionResponse settle(@PathVariable Long id, @RequestBody SettleRequest request) {
        return tableSessionService.settle(id, request);
    }

    @PostMapping("/{id}/settle-orders")
    public SessionResponse settleOrders(@PathVariable Long id,
                                        @RequestBody SplitSettleRequest request) {
        return tableSessionService.settleOrders(
                id,
                request == null ? null : request.orderIds(),
                new SettleRequest(
                        request == null ? null : request.paymentMethod(),
                        request == null ? null : request.reference()));
    }

    @PostMapping("/{id}/transfer")
    public SessionResponse transfer(@PathVariable Long id,
                                    @RequestBody TransferRequest request) {
        return tableSessionService.transfer(id, request == null ? null : request.targetTableId());
    }

    @PostMapping("/{id}/cancel")
    public SessionResponse cancel(@PathVariable Long id) {
        return tableSessionService.cancel(id);
    }
}
