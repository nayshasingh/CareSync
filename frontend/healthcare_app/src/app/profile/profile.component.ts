import { Component, effect, inject, input, OnInit, signal, ViewEncapsulation } from '@angular/core';
import { AuthApiService } from '../../services/authapi.service';
import { AppointmentApiService } from '../../services/appointmentapi.service';
import { AppointmentComponent } from '../appointment/appointment.component';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import {MatInputModule} from '@angular/material/input';
import {MatSelectModule} from '@angular/material/select';
import { UserData } from '../models/UserData';
import { UserApiService } from '../../services/userapi.service';
import { ToastrService } from 'ngx-toastr';
import { ToastManagerService } from '../../services/toastr.service';
import { ValidationService } from '../../services/validation.service';
import { TitleCasePipe } from '@angular/common';
import { User } from '../models/User';
import { Appointment } from '../models/Appointment';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import {MatPaginatorModule, PageEvent} from '@angular/material/paginator'


@Component({
  selector: 'app-profile',
  imports: [AppointmentComponent, ReactiveFormsModule, MatSelectModule, MatInputModule, MatIconModule,TitleCasePipe, MatButtonModule, MatPaginatorModule],
  templateUrl: './profile.component.html',
  styleUrl: './profile.component.css',
  encapsulation: ViewEncapsulation.None
})
export class ProfileComponent implements OnInit{
  hide = signal(true);
  currentLoggedInUser = signal<User | null>(null);
  user = signal<User | null>(null);
  appointments = signal<Appointment[]>([]);
  editProfile = signal(false);
  pageSize = signal<number>(10);
  currentPage = signal<number>(0);
  totalAppointments = signal<number>(0);
  private appointmentFilters = {
    status: '',
    patientName: '',
    doctorName: '',
    appointmentId: ''
  };

  userId = input.required<string>();

  authService = inject(AuthApiService);
  appointmentService = inject(AppointmentApiService);
  userService = inject(UserApiService);
  toastr = inject(ToastrService);
  toastManagerService = inject(ToastManagerService);
  validationService = inject(ValidationService);

  // Filter appointments form
  filterForm = new FormGroup({
    appointmentId : new FormControl(''),
    patientName : new FormControl(''),
    doctorName : new FormControl(''),
    status : new FormControl('')
  })

  // Edit user profile form
  editProfileForm = new FormGroup({
    name : new FormControl('', {
      validators: [Validators.required, Validators.minLength(2), this.validationService.noWhiteSpaceMinLengthValidator(2)]
    }),
    password : new FormControl('', {
      validators: [Validators.pattern(/^$|^(?=.*[A-Za-z])(?=.*\d)(?=.*[@#$%^&+=!])[A-Za-z\d@#$%^&+=!]{8,20}$/)]
    }),
    currentPassword : new FormControl(''),
    phone : new FormControl('', {
      validators: [Validators.required, Validators.pattern("\\d{10}")]
    })
  })

  // Fetching the details of the user, whose profile is visited, and fetching the corresponding appointments of that user
  constructor() {
      effect(() => {
        const userId = this.userId();
        this.appointmentFilters = { status: '', patientName: '', doctorName: '', appointmentId: '' };
        this.filterForm.reset(this.appointmentFilters);
        this.authService.getUserById(userId)?.subscribe({
          next: (user) => {
            this.user.set(user);
            if(this.user() != null){
              this.currentPage.set(0);
              this.loadAppointments();
            }
          },
          error: (err) =>{
            this.toastr.error("No user found!", "Error")
          }
        })
      })

      // Update the fields of the edit profile form, with the details of the current logged in user
      effect(() => {
        if(this.currentLoggedInUser() != null){
          this.editProfileForm.controls.name.setValue(this.currentLoggedInUser()!.name);
          this.editProfileForm.controls.phone.setValue(this.currentLoggedInUser()!.phone);
        }
      })

  }

  // Fetch the details of the currently logged in user
  ngOnInit(): void {
    this.authService.user$.subscribe((loggedInUser) => {
      this.currentLoggedInUser.set(loggedInUser);
    });
  }

  loadAppointments(){
    const user = this.user();
    if(user == null){
      return;
    }

    const appointmentId = this.appointmentFilters.appointmentId;
    if(appointmentId != '' && !/^\d+$/.test(appointmentId)){
      this.appointments.set([]);
      this.totalAppointments.set(0);
      this.toastr.error("Appointment id must be a number", "Invalid filter");
      return;
    }

    this.appointmentService.getAppointmentPage({
      userId: user.userId,
      role: user.role,
      status: this.appointmentFilters.status,
      patientName: this.appointmentFilters.patientName,
      doctorName: this.appointmentFilters.doctorName,
      appointmentId,
      page: this.currentPage(),
      size: this.pageSize()
    }).subscribe({
      next: (page) => {
        if(page.content.length === 0 && page.page > 0){
          this.currentPage.set(page.page - 1);
          this.loadAppointments();
          return;
        }
        this.appointments.set(page.content);
        this.totalAppointments.set(page.totalElements);
      },
      error: (err) => {
        this.appointments.set([]);
        this.totalAppointments.set(0);
        console.log(err);
      }
    })
  }

  onPageChange(event: PageEvent){
    this.pageSize.set(event.pageSize);
    this.currentPage.set(event.pageIndex);
    this.loadAppointments();
  }

  // To check the profile belongs to the currently logged in user, or not
  get isItYourProfile(){
    if(this.currentLoggedInUser() != null)
      return this.userId() == this.currentLoggedInUser()!.userId;
    return false;
  }

  // Getters to check the inputs are valid or not (To show error message in DOM)
  get isNameValid(){
    return this.editProfileForm.controls.name.touched && this.editProfileForm.controls.name.invalid;
  }
  get isPasswordInvalid(){
    return this.editProfileForm.controls.password.touched && this.editProfileForm.controls.password.invalid;
  }
  get isPhoneInvalid(){
    return this.editProfileForm.controls.phone.touched && this.editProfileForm.controls.phone.invalid;
  }

  onFilterSubmit(){
    const appointmentId = this.filterForm.controls.appointmentId.value?.trim() ?? '';
    if(appointmentId != '' && !/^\d+$/.test(appointmentId)){
      this.appointments.set([]);
      this.totalAppointments.set(0);
      this.toastr.error("Appointment id must be a number", "Invalid filter");
      return;
    }
    this.appointmentFilters = {
      status: this.filterForm.controls.status.value ?? '',
      patientName: this.filterForm.controls.patientName.value?.trim() ?? '',
      doctorName: this.filterForm.controls.doctorName.value?.trim() ?? '',
      appointmentId
    };
    this.currentPage.set(0);
    this.loadAppointments();
  }

  // Cancel an appointment
  onCancel(id: string){
    // If user chose 'OK' in the popup, cancel, else not
    const toCancel = confirm("Do you really want to cancel the appointment?")

    if(toCancel){
      // Make API call
      this.appointmentService.cancelAppointment(id).subscribe({
        next: () => {
          this.toastr.success("Appointment cancelled successfully!", "Cancelled")
          this.loadAppointments();
        },
        error: (err) => {
          this.toastr.error(err.error.message, "Cancellation Failed");
        }
      })
    }
  }

  // Complete an appointment
  onComplete(id: string){

    // Make API call
    this.appointmentService.completeAppointment(id).subscribe({
        next: () => {
        this.toastr.success("Appointment completed successfully!", "Completed")
        this.loadAppointments();
      },
      error: (err) => {
        this.toastr.error(err.error.message, "Completion Failed");
      }
    })
  }

  // Show edit profile form
  onEditProfile(){
    this.editProfile.set(true);
  }

  // Hide edit profile form
  onEditProfileCancel(){
    this.editProfile.set(false);
    this.editProfileForm.controls.password.reset();
  }

  // Edit Profile from submit
  onEditProfileSubmitForm(){
    this.editProfileForm.markAllAsTouched()
    if(this.editProfileForm.valid){

      // Request body to be sent
      const newPassword = this.editProfileForm.controls.password.value?.trim() ?? '';
      const currentPassword = this.editProfileForm.controls.currentPassword.value?.trim() ?? '';
      if(newPassword != '' && currentPassword == ''){
        this.toastr.error("Enter your current password to set a new one", "Password");
        return;
      }
      const data: UserData = {
        userId: this.currentLoggedInUser()!.userId,
        name: this.editProfileForm.controls.name.value!.trim(),
        phone: this.editProfileForm.controls.phone.value!,
      }
      if(newPassword != ''){
        data.password = newPassword;
        data.currentPassword = currentPassword;
      }

      // Make the API call
      this.userService.editUserProfile(data).subscribe({
        next: (res) =>{
          this.user.set(res);    // Set the updated user details
          this.authService.getUserDetails();  // Update the state of the app by loading the updated user
          this.editProfile.set(false);
          this.toastr.success("Profile updated successfully!", "Success")
        },
        error: (err) => {
          if(err.error.error){
            let errorMsg = '';
            for(let errKey in err.error){
              if(errKey != 'error' && errKey != 'statusCode'){
                errorMsg += `${err.error[errKey]}\n`
              }
            }
            this.toastr.error(errorMsg, "Failed")
          }else{
            this.toastr.error("Something went wrong, please try again later", "Error")
          }
        }
      })
    }
  }

  // Delete profile
  onDeleteProfile(){
    // If user chose 'OK' in the popup, delete, else not
    const toDelete = window.confirm("Do you really want to delete your profile?")

    if(toDelete){

      // Make the API call
      this.userService.deleteUserById(this.currentLoggedInUser()!.userId).subscribe({
        next: (res) => {
          this.authService.logOutUser();  //logout the user
          this.toastManagerService.setLogOutMessage("Profile deleted successfully!");
        },
        error: (err) => {
          this.toastr.error(err.error.message, "Something went wrong!")
        }
      })
    }
  }

  // Logout the user
  logOut(){
    this.authService.logOutUser();
    this.toastManagerService.setLogOutMessage("Logout successful!");
  }

  // Show/hide password
  togglePasswordShow(event: MouseEvent) {
    this.hide.set(!this.hide());
    event.stopPropagation();
  }
}
