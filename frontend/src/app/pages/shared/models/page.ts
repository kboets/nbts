/** A page of results as returned by the API (Spring Data PagedModel). */
export interface Page<T> {
    content: T[];
    page: {
        size: number;
        /** zero-based page index */
        number: number;
        totalElements: number;
        totalPages: number;
    };
}
