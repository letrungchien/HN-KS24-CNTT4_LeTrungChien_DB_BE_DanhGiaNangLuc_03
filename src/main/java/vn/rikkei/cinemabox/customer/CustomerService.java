public class CustomerService {
    private  final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository){
        this.customerRepository
    }
     public Customer add(Customer customer){
       return  customerRepository.save(customer)
     }
     public List<Customer> get(){
        return customerRepository.findAll();
     }
}