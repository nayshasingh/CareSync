// Represents the UserUpdateDTO in the backend
export interface UserData{
    userId: string,
    name: string,
    phone: string,
    password?: string,
    currentPassword?: string
}