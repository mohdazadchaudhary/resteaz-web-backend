package com.restaurant.backend.service;

import com.restaurant.backend.dto.InventoryDtos.StockAdjustmentRequest;
import com.restaurant.backend.dto.PurchaseDtos.PurchaseItemRequest;
import com.restaurant.backend.dto.PurchaseDtos.PurchaseItemResponse;
import com.restaurant.backend.dto.PurchaseDtos.PurchasePaymentRequest;
import com.restaurant.backend.dto.PurchaseDtos.PurchaseRequest;
import com.restaurant.backend.dto.PurchaseDtos.PurchaseResponse;
import com.restaurant.backend.dto.PurchaseDtos.SupplierRequest;
import com.restaurant.backend.entity.GroceryItem;
import com.restaurant.backend.entity.InventoryTransactionType;
import com.restaurant.backend.entity.Purchase;
import com.restaurant.backend.entity.PurchaseItem;
import com.restaurant.backend.entity.PurchaseStatus;
import com.restaurant.backend.entity.Supplier;
import com.restaurant.backend.repository.GroceryItemRepository;
import com.restaurant.backend.repository.PurchaseRepository;
import com.restaurant.backend.repository.SupplierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * Supplier and purchase management. Receiving a purchase adds stock through
 * InventoryService and tracks the unpaid amount on the supplier.
 */
@Service
public class PurchaseService {

    private final SupplierRepository supplierRepository;
    private final PurchaseRepository purchaseRepository;
    private final GroceryItemRepository groceryItemRepository;
    private final InventoryService inventoryService;
    private final AuditLogService auditLogService;

    public PurchaseService(SupplierRepository supplierRepository,
                           PurchaseRepository purchaseRepository,
                           GroceryItemRepository groceryItemRepository,
                           InventoryService inventoryService,
                           AuditLogService auditLogService) {
        this.supplierRepository = supplierRepository;
        this.purchaseRepository = purchaseRepository;
        this.groceryItemRepository = groceryItemRepository;
        this.inventoryService = inventoryService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<Supplier> getSuppliers() {
        return supplierRepository.findByActiveTrueOrderByNameAsc();
    }

    @Transactional
    public Supplier createSupplier(SupplierRequest request) {
        Supplier supplier = new Supplier();
        applySupplierRequest(supplier, request);
        Supplier saved = supplierRepository.save(supplier);
        auditLogService.record("CREATE", "SUPPLIER", saved.getId(), saved.getName());
        return saved;
    }

    @Transactional
    public Supplier updateSupplier(Long id, SupplierRequest request) {
        Supplier supplier = findSupplier(id);
        applySupplierRequest(supplier, request);
        Supplier saved = supplierRepository.save(supplier);
        auditLogService.record("UPDATE", "SUPPLIER", saved.getId(), saved.getName());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<PurchaseResponse> getPurchases() {
        return purchaseRepository.findAllByOrderByCreatedAtDesc().stream().map(this::mapPurchase).toList();
    }

    @Transactional(readOnly = true)
    public PurchaseResponse getPurchase(Long id) {
        return mapPurchase(findPurchase(id));
    }

    @Transactional
    public PurchaseResponse createPurchase(PurchaseRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Purchase request is required");
        }
        if (request.supplierId() == null) {
            throw new IllegalArgumentException("Supplier is required");
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new IllegalArgumentException("A purchase needs at least one item");
        }
        Supplier supplier = findSupplier(request.supplierId());
        Purchase purchase = new Purchase();
        purchase.setSupplier(supplier);
        purchase.setInvoiceNumber(trimToNull(request.invoiceNumber()));
        purchase.setPurchaseDate(request.purchaseDate() == null ? LocalDate.now() : request.purchaseDate());
        purchase.setNotes(trimToNull(request.notes()));

        BigDecimal total = BigDecimal.ZERO;
        for (PurchaseItemRequest itemRequest : request.items()) {
            if (itemRequest == null || itemRequest.groceryItemId() == null) {
                throw new IllegalArgumentException("Every purchase item needs a grocery item ID");
            }
            if (itemRequest.quantity() == null || itemRequest.quantity().signum() <= 0) {
                throw new IllegalArgumentException("Purchase item quantity must be positive");
            }
            BigDecimal unitCost = itemRequest.unitCost() == null
                    ? BigDecimal.ZERO
                    : itemRequest.unitCost();
            if (unitCost.signum() < 0) {
                throw new IllegalArgumentException("Purchase item cost must be zero or positive");
            }
            GroceryItem groceryItem = groceryItemRepository.findById(itemRequest.groceryItemId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Grocery item not found with id: " + itemRequest.groceryItemId()));
            PurchaseItem purchaseItem = new PurchaseItem();
            purchaseItem.setGroceryItem(groceryItem);
            purchaseItem.setQuantity(itemRequest.quantity());
            purchaseItem.setUnitCost(unitCost);
            purchaseItem.setSubtotal(itemRequest.quantity().multiply(unitCost)
                    .setScale(2, RoundingMode.HALF_UP));
            purchase.addItem(purchaseItem);
            total = total.add(purchaseItem.getSubtotal());
            inventoryService.adjustStock(groceryItem.getId(), new StockAdjustmentRequest(
                    InventoryTransactionType.PURCHASE,
                    itemRequest.quantity(),
                    unitCost,
                    "Purchase " + (purchase.getInvoiceNumber() == null ? "" : purchase.getInvoiceNumber())));
        }

        BigDecimal paidAmount = request.paidAmount() == null ? BigDecimal.ZERO : request.paidAmount();
        if (paidAmount.signum() < 0 || paidAmount.compareTo(total) > 0) {
            throw new IllegalArgumentException(
                    "Paid amount must be between zero and the purchase total");
        }
        purchase.setTotalAmount(total);
        purchase.setPaidAmount(paidAmount);
        purchase.setStatus(statusFor(paidAmount, total));
        supplier.setOutstandingBalance(supplier.getOutstandingBalance().add(total.subtract(paidAmount)));
        supplierRepository.save(supplier);

        Purchase saved = purchaseRepository.save(purchase);
        auditLogService.record("CREATE", "PURCHASE", saved.getId(),
                "Total " + total + ", paid " + paidAmount);
        return mapPurchase(saved);
    }

    @Transactional
    public PurchaseResponse recordPayment(Long purchaseId, PurchasePaymentRequest request) {
        if (request == null || request.amount() == null || request.amount().signum() <= 0) {
            throw new IllegalArgumentException("Payment amount must be positive");
        }
        Purchase purchase = findPurchase(purchaseId);
        BigDecimal remaining = purchase.getTotalAmount().subtract(purchase.getPaidAmount());
        if (request.amount().compareTo(remaining) > 0) {
            throw new IllegalArgumentException(
                    "Payment exceeds the outstanding purchase amount of " + remaining);
        }
        purchase.setPaidAmount(purchase.getPaidAmount().add(request.amount()));
        purchase.setStatus(statusFor(purchase.getPaidAmount(), purchase.getTotalAmount()));
        Supplier supplier = purchase.getSupplier();
        supplier.setOutstandingBalance(
                supplier.getOutstandingBalance().subtract(request.amount()).max(BigDecimal.ZERO));
        supplierRepository.save(supplier);
        Purchase saved = purchaseRepository.save(purchase);
        auditLogService.record("PAYMENT", "PURCHASE", saved.getId(),
                "Paid " + request.amount() + (request.note() == null ? "" : " - " + request.note()));
        return mapPurchase(saved);
    }

    private Supplier findSupplier(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("Supplier ID is required");
        }
        return supplierRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found with id: " + id));
    }

    private Purchase findPurchase(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("Purchase ID is required");
        }
        return purchaseRepository.findWithItemsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Purchase not found with id: " + id));
    }

    private void applySupplierRequest(Supplier supplier, SupplierRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Supplier request is required");
        }
        String name = trimToNull(request.name());
        if (name == null) {
            throw new IllegalArgumentException("Supplier name is required");
        }
        supplier.setName(name);
        supplier.setContactName(trimToNull(request.contactName()));
        supplier.setPhone(trimToNull(request.phone()));
        supplier.setEmail(trimToNull(request.email()));
        supplier.setAddress(trimToNull(request.address()));
    }

    private PurchaseStatus statusFor(BigDecimal paid, BigDecimal total) {
        if (paid.signum() == 0) {
            return PurchaseStatus.PENDING;
        }
        return paid.compareTo(total) >= 0 ? PurchaseStatus.PAID : PurchaseStatus.PARTIALLY_PAID;
    }

    private PurchaseResponse mapPurchase(Purchase purchase) {
        List<PurchaseItemResponse> items = purchase.getItems().stream()
                .map(item -> new PurchaseItemResponse(
                        item.getGroceryItem().getId(),
                        item.getGroceryItem().getName(),
                        item.getQuantity(),
                        item.getUnitCost(),
                        item.getSubtotal()))
                .toList();
        return new PurchaseResponse(
                purchase.getId(),
                purchase.getSupplier().getId(),
                purchase.getSupplier().getName(),
                purchase.getInvoiceNumber(),
                purchase.getPurchaseDate(),
                purchase.getTotalAmount(),
                purchase.getPaidAmount(),
                purchase.getStatus().name(),
                purchase.getNotes(),
                purchase.getCreatedAt(),
                items);
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
