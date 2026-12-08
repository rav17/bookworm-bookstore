package com.bookworm.catalog.web;

import com.bookworm.catalog.book.BookDetailService;
import com.bookworm.catalog.book.BookSearchService;
import com.bookworm.catalog.book.InvalidSearchCriteriaException;
import com.bookworm.catalog.book.RelatedBookService;
import com.bookworm.catalog.category.CategoryData;
import com.bookworm.catalog.category.CategoryReadService;
import com.bookworm.catalog.home.CatalogueHomeService;
import com.bookworm.catalog.publisher.PublisherData;
import com.bookworm.catalog.publisher.PublisherReadService;
import com.bookworm.contract.api.CatalogueApi;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.contract.model.BookDetail;
import com.bookworm.contract.model.BookPage;
import com.bookworm.contract.model.BookSummary;
import com.bookworm.contract.model.Category;
import com.bookworm.contract.model.HomeResponse;
import com.bookworm.contract.model.Publisher;
import com.bookworm.platform.error.ProblemFactory;
import com.bookworm.platform.error.RequestValidationException;
import com.bookworm.platform.security.MemberPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CatalogueController implements CatalogueApi {

    private final CategoryReadService categoryReads;
    private final PublisherReadService publisherReads;
    private final BookSearchService bookSearch;
    private final BookDetailService bookDetails;
    private final RelatedBookService relatedBooks;
    private final CatalogueHomeService home;

    public CatalogueController(
            CategoryReadService categoryReads,
            PublisherReadService publisherReads,
            BookSearchService bookSearch,
            BookDetailService bookDetails,
            RelatedBookService relatedBooks,
            CatalogueHomeService home) {
        this.categoryReads = categoryReads;
        this.publisherReads = publisherReads;
        this.bookSearch = bookSearch;
        this.bookDetails = bookDetails;
        this.relatedBooks = relatedBooks;
        this.home = home;
    }

    @Override
    public ResponseEntity<List<Category>> listCategories() {
        return ResponseEntity.ok(categoryReads.list().stream().map(CatalogueController::toContract).toList());
    }

    @Override
    public ResponseEntity<List<Publisher>> listPublishers() {
        return ResponseEntity.ok(publisherReads.list().stream().map(CatalogueController::toContract).toList());
    }

    @Override
    public ResponseEntity<BookPage> searchBooks(
            String q,
            UUID categoryId,
            UUID publisherId,
            String language,
            String format,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Integer page,
            Integer size,
            String sort) {
        try {
            return ResponseEntity.ok(bookSearch.search(
                    q, categoryId, publisherId, language, format, minPrice, maxPrice, page, size, sort, currentMemberId()));
        } catch (InvalidSearchCriteriaException invalidCriteria) {
            throw new RequestValidationException();
        }
    }

    @Override
    public ResponseEntity<BookDetail> getBook(UUID bookId) {
        return ResponseEntity.ok(bookDetails.get(bookId, currentMemberId()));
    }

    @Override
    public ResponseEntity<List<BookSummary>> listRelatedBooks(UUID bookId) {
        return ResponseEntity.ok(relatedBooks.list(bookId, currentMemberId()));
    }

    @Override
    public ResponseEntity<HomeResponse> getCatalogueHome() {
        return ResponseEntity.ok(home.getHome(currentMemberId()));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleInvalidCatalogueParameter(
            ConstraintViolationException invalidParameter, HttpServletRequest request) {
        ProblemDetail problem = ProblemFactory.create(ErrorCode.VALIDATION_FAILED, request);
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    private static Category toContract(CategoryData category) {
        return new Category(category.id(), category.name(), category.slug(), category.displayOrder());
    }

    private static Publisher toContract(PublisherData publisher) {
        return new Publisher(publisher.id(), publisher.name());
    }

    private static UUID currentMemberId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        return principal instanceof MemberPrincipal memberPrincipal ? memberPrincipal.memberId() : null;
    }
}
