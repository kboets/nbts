export class Result<T> {
    data: T | undefined;
    error?: string;
    /** the data is being retrieved */
    loading?: boolean;
}
