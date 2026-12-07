package com.restaurant.backend.service;

import com.restaurant.backend.dto.InventoryDtos.GroceryItemRequest;
import com.restaurant.backend.dto.InventoryDtos.GroceryItemResponse;
import com.restaurant.backend.dto.InventoryDtos.InventorySummaryResponse;
import com.restaurant.backend.dto.InventoryDtos.InventoryTransactionResponse;
import com.restaurant.backend.dto.InventoryDtos.StockAdjustmentRequest;
import com.restaurant.backend.entity.GroceryItem;
import com.restaurant.backend.entity.InventoryTransaction;
import com.restaurant.backend.entity.InventoryTransactionType;
import com.restaurant.backend.entity.Supplier;
import com.restaurant.backend.repository.GroceryItemRepository;
import com.restaurant.backend.repository.InventoryTransactionRepository;
import com.restaurant.backend.repository.SupplierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * Grocery stock management: item master data, stock movements and alerts.
 * Every movement is written to the inventory ledger in the same transaction.
 */
@Service
public class InventoryService {

    private final GroceryItemRepository itemRepository;
    private final InventoryTransactionRepository transactionRepository;
    private final SupplierRepository supplierRepository;
    private final AuditLogService auditLogService;

    public InventoryService(GroceryItemRepository itemRepository,
                            InventoryTransactionRepository transactionRepository,
                            SupplierRepository supplierRepository,
                            AuditLogService auditLogService) {
        this.itemRepository = itemRepository;
        this.transactionRepository = transactionRepository;
        this.supplierRepository = supplierRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<GroceryItemResponse> getItems() {
        LocalDate today = LocalDate.now();
        return itemRepository.findByActiveTrueOrderByNameAsc().stream()
                .map(item -> mapItem(item, today))
                .toList();
    }

    @Transactional
    public GroceryItemResponse createItem(GroceryItemRequest request) {
        GroceryItem item = new GroceryItem();
        applyItemRequest(item, request);
        GroceryItem saved = itemRepository.save(item);
        auditLogService.record("CREATE", "GROCERY_ITEM", saved.getId(), saved.getName());
        return mapItem(saved, LocalDate.now());
    }

    @Transactional
    public GroceryItemResponse updateItem(Long id, GroceryItemRequest request) {
        GroceryItem item = findItem(id);
        applyItemRequest(item, request);
        GroceryItem saved = itemRepository.save(item);
        auditLogService.record("UPDATE", "GROCERY_ITEM", saved.getId(), saved.getName());
        return mapItem(saved, LocalDate.now());
    }

    @Transactional
    public GroceryItemResponse deactivateItem(Long id) {
        GroceryItem item = findItem(id);
        item.setActive(false);
        GroceryItem saved = itemRepository.save(item);
        auditLogService.record("DEACTIVATE", "GROCERY_ITEM", saved.getId(), saved.getName());
        return mapItem(saved, LocalDate.now());
    }

    @Transactional
    public GroceryItemResponse adjustStock(Long itemId, StockAdjustmentRequest request) {
        if (request == null || request.type() == null) {
            throw new IllegalArgumentException("Stock movement type is required");
        }
        if (request.quantity() == null || request.quantity().signum() == 0) {
            throw new IllegalArgumentException("Stock movement quantity must not be zero");
        }
        GroceryItem item = findItem(itemId);
        BigDecimal delta = signedDelta(request.type(), request.quantity());
        BigDecimal newStock = item.getStockQuantity().add(delta);
        if (newStock.signum() < 0) {
            throw new IllegalStateException("Insufficient stock for " + item.getName()
                    + ": available " + item.getStockQuantity() + " " + item.getUnit());
        }
        item.setStockQuantity(newStock);
        if (request.unitCost() != null && request.unitCost().signum() > 0) {
            item.setPurchasePrice(request.unitCost());
        }
        itemRepository.save(item);

        InventoryTransaction transaction = new InventoryTransaction();
        transaction.setItem(item);
        transaction.setType(request.type());
        transaction.setQuantity(delta);
        transaction.setUnitCost(request.unitCost());
        transaction.setTotalCost(request.unitCost() == null
                ? null
                : request.unitCost().multiply(delta.abs()).setScale(2, RoundingMode.HALF_UP));
        transaction.setNote(trimToNull(request.note()));
        transaction.setCreatedBy("ADMIN");
        transactionRepository.save(transaction);

        auditLogService.record("STOCK_" + request.type().name(), "GROCERY_ITEM", item.getId(),
                delta.stripTrailingZeros().toPlainString() + " " + item.getUnit());
        return mapItem(item, LocalDate.now());
    }

    @Transactional(readOnly = true)
    public List<InventoryTransactionResponse> getTransactions(Long itemId) {
        List<InventoryTransaction> transactions = itemId == null
                ? transactionRepository.findTop100ByOrderByCreatedAtDesc()
                : transactionRepository.findByItemIdOrderByCreatedAtDesc(itemId);
        return transactions.stream().map(this::mapTransaction).toList();
    }

    @Transactional(readOnly = true)
    public InventorySummaryResponse getSummary() {
        List<GroceryItem> items = itemRepository.findByActiveTrueOrderByNameAsc();
        LocalDate today = LocalDate.now();
        BigDecimal stockValue = items.stream()
                .map(item -> item.getStockQuantity().multiply(item.getPurchasePrice()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        long lowStock = items.stream().filter(GroceryItem::isLowStock).count();
        long expiring = items.stream().filter(item -> item.isExpiringSoon(today)).count();
        long transactionsToday = transactionRepository.countByCreatedAtBetween(
                today.atStartOfDay(), today.plusDays(1).atStartOfDay());
        return new InventorySummaryResponse(items.size(), lowStock, expiring, stockValue, transactionsToday);
    }

    private GroceryItem findItem(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("Grocery item ID is required");
        }
        return itemRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Grocery item not found with id: " + id));
    }

    private void applyItemRequest(GroceryItem item, GroceryItemRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Grocery item request is required");
        }
        String name = trimToNull(request.name());
        if (name == null) {
            throw new IllegalArgumentException("Grocery item name is required");
        }
        if (name.length() > 120) {
            throw new IllegalArgumentException("Grocery item name must be at most 120 characters");
        }
        String unit = trimToNull(request.unit());
        if (unit == null) {
            throw new IllegalArgumentException("Grocery item unit is required");
        }
        BigDecimal minimumStock = request.minimumStock() == null
                ? BigDecimal.ZERO
                : request.minimumStock();
        BigDecimal purchasePrice = request.purchasePrice() == null
                ? BigDecimal.ZERO
                : request.purchasePrice();
        if (minimumStock.signum() < 0 || purchasePrice.signum() < 0) {
            throw new IllegalArgumentException("Minimum stock and purchase price must be zero or positive");
        }
        item.setName(name);
        item.setCategory(trimToNull(request.category()));
        item.setUnit(unit);
        item.setMinimumStock(minimumStock);
        item.setPurchasePrice(purchasePrice);
        item.setExpiryDate(request.expiryDate());
        item.setStorageLocation(trimToNull(request.storageLocation()));
        if (request.supplierId() == null) {
            item.setSupplier(null);
        } else {
            Supplier supplier = supplierRepository.findById(request.supplierId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Supplier not found with id: " + request.supplierId()));
            item.setSupplier(supplier);
        }
    }

    private BigDecimal signedDelta(InventoryTransactionType type, BigDecimal quantity) {
        return switch (type) {
            case PURCHASE, TRANSFER_IN -> quantity.abs();
            case CONSUMPTION, WASTAGE, TRANSFER_OUT -> quantity.abs().negate();
            case ADJUSTMENT -> quantity;
        };
    }

    private GroceryItemResponse mapItem(GroceryItem item, LocalDate today) {
        return new GroceryItemResponse(
                item.getId(),
                item.getName(),
                item.getCategory(),
                item.getUnit(),
                item.getStockQuantity(),
                item.getMinimumStock(),
                item.getPurchasePrice(),
                item.getStockQuantity().multiply(item.getPurchasePrice()).setScale(2, RoundingMode.HALF_UP),
                item.getExpiryDate(),
                item.getStorageLocation(),
                item.getSupplier() == null ? null : item.getSupplier().getId(),
                item.getSupplier() == null ? null : item.getSupplier().getName(),
                item.isLowStock(),
                item.isExpiringSoon(today),
                item.isActive());
    }

    private InventoryTransactionResponse mapTransaction(InventoryTransaction transaction) {
        return new InventoryTransactionResponse(
                transaction.getId(),
                transaction.getItem().getId(),
                transaction.getItem().getName(),
                transaction.getType().name(),
                transaction.getQuantity(),
                transaction.getUnitCost(),
                transaction.getTotalCost(),
                transaction.getNote(),
                transaction.getCreatedBy(),
                transaction.getCreatedAt());
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
