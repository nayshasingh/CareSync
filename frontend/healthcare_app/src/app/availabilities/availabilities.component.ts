import { Component, inject, OnInit, signal } from '@angular/core';
import { AuthApiService } from '../../services/authapi.service';
import { AvailabilityApiService } from '../../services/availabilityapi.service';
import { AvailabilityComponent } from '../availability/availability.component';
import {MatInputModule} from '@angular/material/input';
import {MatFormFieldModule} from '@angular/material/form-field';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { AvailabilityData } from '../models/AvailabilityData';
import { AppointmentData } from '../models/AppointmentData';
import { AppointmentApiService } from '../../services/appointmentapi.service';
import { ToastrService } from 'ngx-toastr';
import { Availability } from '../models/Availability';
import { User } from '../models/User';
import {MatPaginatorModule, PageEvent} from '@angular/material/paginator'

@Component({
  selector: 'app-availabilities',
  imports: [AvailabilityComponent, MatInputModule, MatFormFieldModule, ReactiveFormsModule, MatPaginatorModule],
  templateUrl: './availabilities.component.html',
  styleUrl: './availabilities.component.css'
})
export class AvailabilitiesComponent implements OnInit{

  currentLoggedInUser = signal<User | null>(null);
  availabilities = signal<Availability[]>([]);
  formSubmitted = signal(false);

  pageSize = signal<number>(10);
  currentPage = signal<number>(0);
  totalAvailabilities = signal<number>(0);
  availabilityFiltersApplied = signal(false);
  private availabilityFilters = {
    doctorName: '',
    timeSlotStart: '',
    timeSlotEnd: ''
  };

  authService = inject(AuthApiService);
  availabilityService = inject(AvailabilityApiService);
  appointmentService = inject(AppointmentApiService);
  toastr = inject(ToastrService);

  // Create availability form
  availabilityForm = new FormGroup({
    timeSlotStart: new FormControl('', {
      validators: [Validators.required]
    }),
    timeSlotEnd: new FormControl('', {
      validators: [Validators.required]
    }),
  })

  // Filter availabilities form
  filterAvailabilityForm = new FormGroup({
    doctorName: new FormControl(''),
    timeSlotStart: new FormControl(''),
    timeSlotEnd: new FormControl(''),
  })

  ngOnInit(): void {
    this.authService.user$.subscribe((user) =>{
      this.currentLoggedInUser.set(user);
      if(user != null){
        this.currentPage.set(0);
        this.loadAvailabilities();
      }
    })
  }

  loadAvailabilities(){
    const user = this.currentLoggedInUser();
    if(user == null){
      return;
    }

    this.availabilityService.getAvailabilityPage({
      doctorId: user.role === 'DOCTOR' ? user.userId : undefined,
      doctorName: this.availabilityFilters.doctorName,
      timeSlotStart: this.availabilityFilters.timeSlotStart,
      timeSlotEnd: this.availabilityFilters.timeSlotEnd,
      availableOnly: user.role === 'PATIENT' || this.availabilityFiltersApplied(),
      page: this.currentPage(),
      size: this.pageSize()
    }).subscribe({
      next: (page) => {
        if(page.content.length === 0 && page.page > 0){
          this.currentPage.set(page.page - 1);
          this.loadAvailabilities();
          return;
        }
        this.availabilities.set(page.content);
        this.totalAvailabilities.set(page.totalElements);
      },
      error: (err) => {
        this.availabilities.set([]);
        this.totalAvailabilities.set(0);
        console.log(err);
      }
    })
  }

  onPageChange(event: PageEvent){
    this.pageSize.set(event.pageSize);
    this.currentPage.set(event.pageIndex);
    this.loadAvailabilities();
  }


  // Getters to check whether the inputs are valid or not
  get isTimeSlotStartInvalid(){
    return this.availabilityForm.controls.timeSlotStart.touched && this.availabilityForm.controls.timeSlotStart.value == '';
  }
  get isTimeSlotEndInvalid(){
    return this.availabilityForm.controls.timeSlotEnd.touched && this.availabilityForm.controls.timeSlotEnd.value == '';
  }

  // When submit button is clicked, check whether some data is given, if not clicked, the input fields are just touched and focus goes off, check whether is it ''
  get slotStartInvalid(){
    return this.formSubmitted() ? this.availabilityForm.controls.timeSlotStart.invalid: this.isTimeSlotStartInvalid;
  }

  get slotEndInvalid(){
    return this.formSubmitted() ? this.availabilityForm.controls.timeSlotEnd.invalid: this.isTimeSlotEndInvalid;
  }

  // Create a new availability
  onCreateSubmit(){
    this.formSubmitted.set(true)
    if(this.availabilityForm.valid){

      // Request body to be sent
      const data: AvailabilityData = {
        doctorId: this.currentLoggedInUser()!.userId,
        timeSlotStart: this.availabilityForm.controls.timeSlotStart.value!,
        timeSlotEnd: this.availabilityForm.controls.timeSlotEnd.value!,
      }

      // Make the API call
      this.availabilityService.createAvailability(data).subscribe({
        next: () => {
          this.currentPage.set(0);
          this.loadAvailabilities();
          this.toastr.success("Availability slot created successfully", "Created")
          this.availabilityForm.reset();
          // This part is required, as we set the initital values as '', and written the logic in the getter based on it
          this.availabilityForm.controls.timeSlotStart.setValue('');
          this.availabilityForm.controls.timeSlotEnd.setValue('');
          this.formSubmitted.set(false)
        },
        error: (err) => {
          if(err.error.error){
            let errorMsg = '';
            for(let errKey in err.error){
              if(errKey != 'error' && errKey != 'statusCode'){
                errorMsg += `${err.error[errKey]}\n`
              }
            }
            this.toastr.error(errorMsg, "Creation Failed")
          }else{
            this.toastr.error("Something went wrong, please try again later", "Error")
          }
        }
      })
    }
  }

  // Book a new appointment using a selected availabililty
  onBook(data: {doctorId: string, timeSlotStart: string, timeSlotEnd: string, availabilityId: string}){

    // Request body to be sent
    const appointmentData: AppointmentData = {
      patientId: this.currentLoggedInUser()!.userId,
      doctorId: data.doctorId,
      timeSlotStart: data.timeSlotStart,
      timeSlotEnd: data.timeSlotEnd,
      availabilityId: data.availabilityId
    }

    // Make the API call
    this.appointmentService.bookAppointment(appointmentData).subscribe({
      next: (res) => {
        this.loadAvailabilities();
        this.toastr.success(`New appointment booked with id: ${res.appointmentId}`, "Appointment Booked")
      },
      error: (err) => {
        this.toastr.error(err.error.message, "Appointment booking failed")
      }
    })
  }

  // Edit an availability
  onEdit(data: {availabilityId: string, timeSlotStart: string, timeSlotEnd: string}){

    // Request body to be sent
    const editAvailabilityData = {
      doctorId: this.currentLoggedInUser()!.userId,
      ...data
    }

    // Make the API call
    this.availabilityService.editAvailability(editAvailabilityData).subscribe({
      next: () => {
        this.loadAvailabilities();
        this.toastr.success("Availability slot updated successfully!", "Updated")
      }, 
      error: (err) => {
        if(err.error.error){
          let errorMsg = '';
          for(let errKey in err.error){
            if(errKey != 'error' && errKey != 'statusCode'){
              errorMsg += `${err.error[errKey]}\n`
            }
          }
          this.toastr.error(errorMsg, "Updation Failed")
        }else{
          this.toastr.error("Something went wrong, please try again later", "Error")
        }
      }
    })
  }

  // Delete an availability
  onDelete(id: string){
    // If 'OK' is chosen in the popup, delete, else not
    const confirmDelete = confirm("Do you really want to delete the slot?")

    if(confirmDelete){
      // Make the APi call
      this.availabilityService.deleteAvailabilityById(id).subscribe({
        next: () => {
          this.loadAvailabilities();
          this.toastr.success("Availability slot deleted successfully!", "Deleted")
        },
        error: (err) => {
          this.toastr.error(err.error.message, "Failed to delete")
        }
      })
    }
  }

  onFilterSubmit(){
    this.availabilityFilters = {
      doctorName: this.filterAvailabilityForm.controls.doctorName.value?.trim() ?? '',
      timeSlotStart: this.filterAvailabilityForm.controls.timeSlotStart.value ?? '',
      timeSlotEnd: this.filterAvailabilityForm.controls.timeSlotEnd.value ?? ''
    };
    this.availabilityFiltersApplied.set(true);
    this.currentPage.set(0);
    this.loadAvailabilities();
  }

}
