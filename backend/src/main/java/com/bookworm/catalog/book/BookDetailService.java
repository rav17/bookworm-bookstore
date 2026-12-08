package com.bookworm.catalog.book;

import com.bookworm.catalog.access.BookAccessService;
import com.bookworm.contract.model.AuthorDetail;
import com.bookworm.contract.model.BookDetail;
import com.bookworm.contract.model.Price;
import com.bookworm.platform.error.ResourceNotFoundException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookDetailService {

    private final BookDetailRepository details;
    private final BookAccessService bookAccess;

    public BookDetailService(BookDetailRepository details, BookAccessService bookAccess) {
        this.details = details;
        this.bookAccess = bookAccess;
    }

    @Transactional(readOnly = true)
    public BookDetail get(UUID bookId) {
        return get(bookId, null);
    }

    @Transactional(readOnly = true)
    public BookDetail get(UUID bookId, UUID memberId) {
        BookDetailData data = details.findById(bookId, bookAccess.readContext(memberId))
                .orElseThrow(ResourceNotFoundException::new);
        return new BookDetail(
                        data.id(),
                        data.title(),
                        data.description(),
                        data.authors().stream()
                                .map(author -> new AuthorDetail(author.name()).biography(author.biography()))
                                .toList(),
                        data.formats().stream()
                                .map(format -> new com.bookworm.contract.model.BookFormat(
                                        format.id(), format.format(), new Price(format.amount(), format.currency())))
                                .toList(),
                        data.genres(),
                        data.language(),
                        new com.bookworm.contract.model.Publisher(data.publisherId(), data.publisherName()),
                        data.available())
                .rating(data.rating())
                .copiesSold(data.copiesSold() == null ? null : Math.toIntExact(data.copiesSold()))
                .tentativeDeliveryDate(data.tentativeDeliveryDate());
    }
}
